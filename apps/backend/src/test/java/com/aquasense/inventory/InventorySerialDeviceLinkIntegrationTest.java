package com.aquasense.inventory;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.device.api.FieldInstallationApi;
import com.aquasense.device.application.DeviceRegistryService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.inventory.api.FieldStockApi;
import com.aquasense.inventory.application.CustodyStockLocationService;
import com.aquasense.inventory.application.InventorySerialUnitService;
import com.aquasense.inventory.application.StockMovementService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InventorySerialDeviceLinkIntegrationTest extends PostgresIntegrationTest {

    static final UUID SEED_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired private FieldStockApi fieldStock;
    @Autowired private InventorySerialUnitService serials;
    @Autowired private StockMovementService movements;
    @Autowired private DeviceRegistryService devices;
    @Autowired private FieldInstallationApi installations;
    @Autowired private CustodyStockLocationService custodyStockLocationService;

    private UUID tenantId;
    private UUID holderUserId;
    private UUID levelId;
    private UUID orgUnit;
    private UUID itemId;
    private UUID locationId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Serial Link Tenant", "TEN-SRL-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("serial-link-admin", "srl@example.com", "Serial Admin");
        holderUserId = admin.getId();
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        levelId = createLevel("Utility", "UTILITY", 1);
        orgUnit = createUnit(levelId, "Store", "STORE");
        locationId = createLocation(orgUnit, "Main", "MAIN");
        itemId = createItem("MTR-15-S", "15mm meter", true);
    }

    @Test
    void prelinkLeavesStockAvailableUntilOneAuthorizedClaimAndDoesNotActivateDevice() throws Exception {
        UUID other = createUnit(levelId, "Other", "OTHER");
        UUID unitId;
        UUID deviceId;
        String serial = "SN-FIELD";
        authenticate();
        try {
            deviceId = devices.registerDevice(SEED_MODEL_ID, serial, "meter/field", null).getId();
            unitId = serials.receive(itemId, locationId, serial, "GRN").getId();
            assertThat(fieldStock.available(holderUserId, orgUnit, null, 10)).isEmpty();
            assertThatThrownBy(() -> fieldStock.claim(holderUserId, orgUnit, unitId, serial, UUID.randomUUID()))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            clearAuthentication();
        }
        MvcResult linked = mockMvc.perform(post("/api/v1/inventory/serials/{id}/link-device", unitId)
                        .param("issue", "false")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceId\":\"" + deviceId + "\"}")
                        .with(csrf()))
                .andExpect(status().isOk()).andReturn();
        assertThat(objectMapper.readTree(linked.getResponse().getContentAsString()).get("status").asText())
                .isEqualTo("IN_STOCK");
        authenticate();
        UUID custodyLocationId;
        UUID workOrderId = UUID.randomUUID();
        try {
            custodyLocationId =
                    custodyStockLocationService.ensureCustodyLocation(orgUnit, holderUserId).getId();
            serials.transfer(unitId, custodyLocationId, "TO-CUSTODY");
            assertThat(fieldStock.available(holderUserId, other, null, 10)).isEmpty();
            assertThat(fieldStock.available(holderUserId, orgUnit, "not-matching", 10)).isEmpty();
            assertThat(fieldStock.available(holderUserId, orgUnit, "field", 1)).containsExactly(
                    new FieldStockApi.Meter(unitId, deviceId, serial, "AS-WM-100"));
            assertThatThrownBy(() -> fieldStock.claim(holderUserId, other, unitId, serial, workOrderId))
                    .hasMessageContaining("not found");
            assertThatThrownBy(() -> fieldStock.claim(holderUserId, orgUnit, unitId, "sn-field", workOrderId))
                    .isInstanceOf(ResponseStatusException.class);
            assertThat(fieldStock.claim(holderUserId, orgUnit, unitId, serial, workOrderId).deviceId())
                    .isEqualTo(deviceId);
            assertThatThrownBy(() -> fieldStock.claim(holderUserId, orgUnit, unitId, serial, workOrderId))
                    .isInstanceOf(ResponseStatusException.class);
            assertThat(fieldStock.available(holderUserId, orgUnit, null, 10)).isEmpty();
            assertThat(movements.listMovements(itemId, custodyLocationId, "ISSUE", PageRequest.of(0, 10))
                    .getTotalElements()).isOne();
            assertThat(movements.listBalances(itemId, custodyLocationId, PageRequest.of(0, 10))
                    .getContent().getFirst().getQuantityOnHand()).isZero();
            installations.validateAvailable(deviceId, serial);
        } finally {
            clearAuthentication();
        }
    }

    private void authenticate() {
        TenantContext.setTenantId(tenantId);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("serial-link-admin", null, List.of()));
    }

    private void clearAuthentication() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    void linksInStockSerialToDeviceWithMatchingSerial() throws Exception {
        String serial = "SN-LINK-9001";
        MvcResult received = mockMvc.perform(post("/api/v1/inventory/serials")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "serialNumber": "%s",
                                  "referenceNumber": "GRN-1"
                                }
                                """
                                        .formatted(itemId, locationId, serial))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID unitId = UUID.fromString(
                objectMapper.readTree(received.getResponse().getContentAsString()).get("id").asText());

        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "%s",
                                  "externalDeviceId": "mqtt/t/meter-%s"
                                }
                                """
                                        .formatted(SEED_MODEL_ID, serial, serial))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID deviceId = UUID.fromString(
                objectMapper.readTree(device.getResponse().getContentAsString()).get("id").asText());

        MvcResult linked = mockMvc.perform(post("/api/v1/inventory/serials/{id}/link-device", unitId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"deviceId": "%s"}
                                """.formatted(deviceId))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(linked.getResponse().getContentAsString());
        assertThat(body.get("status").asText()).isEqualTo("INSTALLED");
        assertThat(body.get("deviceId").asText()).isEqualTo(deviceId.toString());
        assertThat(body.get("stockLocationId").isNull()).isTrue();
    }

    private UUID createItem(String code, String name, boolean tracksSerial) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "itemCode": "%s",
                                  "name": "%s",
                                  "category": "METER",
                                  "unitOfMeasure": "EACH",
                                  "tracksSerial": %s
                                }
                                """
                                        .formatted(code, name, tracksSerial))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createLocation(UUID orgUnitId, String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/locations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "organizationUnitId": "%s",
                                  "name": "%s",
                                  "code": "%s"
                                }
                                """
                                        .formatted(orgUnitId, name, code))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createLevel(String name, String code, int depth) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "%s",
                                  "code": "%s",
                                  "depth": %d,
                                  "allowedParentLevelIds": []
                                }
                                """
                                        .formatted(name, code, depth))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createUnit(UUID levelId, String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "levelId": "%s",
                                  "parentId": null,
                                  "name": "%s",
                                  "code": "%s"
                                }
                                """
                                        .formatted(levelId, name, code))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }
}
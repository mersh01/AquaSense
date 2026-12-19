package com.aquasense.device;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.device.api.FieldInstallationApi;
import com.aquasense.device.application.DeviceInstallationManagementService;
import com.aquasense.device.application.DeviceRegistryService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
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
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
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
class DeviceInstallationIntegrationTest extends PostgresIntegrationTest {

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

    @Autowired private DeviceRegistryService devices;
    @Autowired private FieldInstallationApi field;
    @Autowired private DeviceInstallationManagementService history;

    private UUID tenantId;
    private UUID connectionId;
    private UUID deviceId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Install Tenant", "TEN-INST-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("install-admin-9101", "inst@example.com", "Install Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Zone","code":"ZONE","depth":1,"allowedParentLevelIds":[]}
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID levelId = UUID.fromString(
                objectMapper.readTree(level.getResponse().getContentAsString()).get("id").asText());

        MvcResult unit = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"name":"North","code":"NORTH","levelId":"%s","status":"ACTIVE"}
                                """,
                                levelId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());

        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-INST",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Install User"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID customerId = UUID.fromString(objectMapper
                .readTree(customer.getResponse().getContentAsString())
                .get("id")
                .asText());

        MvcResult accounts = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/api/v1/customers/{id}/accounts", customerId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());

        MvcResult connection = mockMvc.perform(post("/api/v1/service-connections")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "accountId": "%s",
                                  "organizationUnitId": "%s",
                                  "connectionNumber": "SC-INST",
                                  "serviceType": "POTABLE_WATER"
                                }
                                """,
                                customerId, accountId, orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        connectionId = UUID.fromString(objectMapper
                .readTree(connection.getResponse().getContentAsString())
                .get("id")
                .asText());

        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-INST-1",
                                  "externalDeviceId": "mqtt/inst/1"
                                }
                                """,
                                SEED_MODEL_ID))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        deviceId = UUID.fromString(
                objectMapper.readTree(device.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    void fieldInstallationChecksExpectedMeterAndRollsBackRemovalWhenGpsFails() {
        TenantContext.setTenantId(tenantId);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("install-admin-9101", null, List.of()));
        try {
            assertThat(field.activeDevice(connectionId)).isNull();
            field.validateAvailable(deviceId, "SN-INST-1");
            assertThatThrownBy(() -> field.validateAvailable(deviceId, "wrong"))
                    .isInstanceOf(ResponseStatusException.class);
            assertThat(field.activeDevice(connectionId)).isNull();
            field.install(connectionId, deviceId, "SN-INST-1", null, "First",
                    BigDecimal.ONE, BigDecimal.ZERO, null);
            assertThatThrownBy(() -> field.validateAvailable(deviceId, "SN-INST-1"))
                    .isInstanceOf(ResponseStatusException.class);
            UUID replacement = devices.registerDevice(SEED_MODEL_ID, "SN-INST-2", "mqtt/inst/2", null).getId();
            assertThatThrownBy(() -> field.install(connectionId, replacement, "SN-INST-2", null,
                    "Stale", BigDecimal.ONE, BigDecimal.ZERO, null)).isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> field.install(connectionId, replacement, "SN-INST-2", UUID.randomUUID(),
                    "Wrong", BigDecimal.ONE, BigDecimal.ZERO, null)).isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> field.install(connectionId, replacement, "SN-INST-2", deviceId,
                    "Invalid GPS", BigDecimal.valueOf(91), BigDecimal.ZERO, null))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(field.activeDevice(connectionId)).isEqualTo(deviceId);
            assertThat(history.listForServiceConnection(connectionId)).hasSize(1);
            field.install(connectionId, replacement, "SN-INST-2", deviceId, "Replacement",
                    BigDecimal.TEN, BigDecimal.ONE, BigDecimal.valueOf(3));
            assertThat(field.activeDevice(connectionId)).isEqualTo(replacement);
            var old = history.listForDevice(deviceId).getFirst();
            assertThat(old.getInstallationStatus()).isEqualTo("REMOVED");
            assertThat(old.getNotes()).isEqualTo("First");
            var installed = devices.getDevice(replacement);
            assertThat(installed.getStatus()).isEqualTo("ACTIVE");
            assertThat(installed.getInstallLocationSource()).isEqualTo("GPS");
            assertThat(installed.getInstallLatitude()).isEqualByComparingTo("10");
            assertThat(installed.getInstallLocationAccuracyMeters()).isEqualByComparingTo("3");
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
        }
    }

    @Test
    void installsDeviceOnConnectionAndRemovesPreservingHistory() throws Exception {
        MvcResult install = mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceId": "%s",
                                  "serviceConnectionId": "%s",
                                  "notes": "Field install"
                                }
                                """,
                                deviceId, connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(install.getResponse().getContentAsString());
        UUID installationId = UUID.fromString(body.get("id").asText());
        assertThat(body.get("installationStatus").asText()).isEqualTo("ACTIVE");

        mockMvc.perform(post("/api/v1/devices/{id}/credentials", deviceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/device-installations/{id}/removal", installationId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Meter replaced\"}")
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceId":"%s","serviceConnectionId":"%s"}
                                """,
                                deviceId, connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }
}
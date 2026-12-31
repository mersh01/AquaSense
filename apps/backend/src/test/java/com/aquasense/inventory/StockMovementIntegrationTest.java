package com.aquasense.inventory;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StockMovementIntegrationTest extends PostgresIntegrationTest {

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

    private UUID tenantId;
    private UUID adminUserId;
    private UUID orgUnitId;
    private UUID itemId;
    private UUID locationA;
    private UUID locationB;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Movement Tenant", "TEN-MOV-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var user = userIdentityService.findOrCreate("mov-admin", "mov@example.com", "Movement Admin");
        adminUserId = user.getId();
        tenantMembershipService.grantMembership(tenantId, user.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        var approver = userIdentityService.findOrCreate("mov-approver", "mov-approver@example.com", "Movement Approver");
        tenantMembershipService.grantMembership(tenantId, approver.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createLevel("Utility", "UTILITY", 1, null);
        orgUnitId = createUnit(levelId, null, "Stores", "STORES");
        locationA = createLocation(orgUnitId, "Store A", "LOC-A");
        locationB = createLocation(orgUnitId, "Store B", "LOC-B");
        itemId = createItem("PART-01", "Gasket", false);
    }

    @Test
    void receiptIssueAndTransferMaintainBalances() throws Exception {
        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 100,
                                  "referenceNumber": "PO-9001"
                                }
                                """
                                        .formatted(itemId, locationA))
                        .with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/inventory/movements/transfer")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "fromLocationId": "%s",
                                  "toLocationId": "%s",
                                  "quantity": 30,
                                  "referenceNumber": "TRF-1"
                                }
                                """
                                        .formatted(itemId, locationA, locationB))
                        .with(csrf()))
                .andExpect(status().isCreated());

        JsonNode balanceA = firstBalance(locationA);
        JsonNode balanceB = firstBalance(locationB);
        assertThat(new BigDecimal(balanceA.get("quantityOnHand").asText())).isEqualByComparingTo("70");
        assertThat(new BigDecimal(balanceB.get("quantityOnHand").asText())).isEqualByComparingTo("30");

        mockMvc.perform(post("/api/v1/inventory/movements/issue")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 100
                                }
                                """
                                        .formatted(itemId, locationA))
                        .with(csrf()))
                .andExpect(status().isConflict());

        MvcResult lowStock = mockMvc.perform(get("/api/v1/inventory/balances/low-stock")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode lowStockPage = objectMapper.readTree(lowStock.getResponse().getContentAsString());
        assertThat(lowStockPage.get("totalElements").asInt()).isZero();
    }

    @Test
    void custodyIssueSucceedsForMovementManagersWithoutHolderAcceptance() throws Exception {
        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 5
                                }
                                """
                                        .formatted(itemId, locationA))
                        .with(csrf()))
                .andExpect(status().isCreated());
        UUID custodyLocationId = com.aquasense.support.InventoryCustodyTestSupport.fundCustodyFromWarehouse(
                mockMvc,
                objectMapper,
                tenantId,
                "mov-admin",
                "mov-approver",
                "mov-admin",
                adminUserId,
                orgUnitId,
                locationA,
                itemId,
                3,
                "mov-custody");

        mockMvc.perform(post("/api/v1/inventory/movements/issue")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 1
                                }
                                """
                                        .formatted(itemId, custodyLocationId))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

  @Test
    void serialTrackedItemRejectsQuantityMovement() throws Exception {
        UUID serialItem = createItem("MTR-SN", "Meter serial", true);
        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 1
                                }
                                """
                                        .formatted(serialItem, locationA))
                        .with(csrf()))
                .andExpect(status().isBadRequest());
    }

    private JsonNode firstBalance(UUID locationId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/inventory/balances")
                        .queryParam("stockLocationId", locationId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(page.get("content")).hasSize(1);
        return page.get("content").get(0);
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
                                  "category": "SPARE",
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

    private UUID createLevel(String name, String code, int depth, java.util.List<UUID> allowedParents)
            throws Exception {
        String allowedParentsJson = "null";
        if (allowedParents != null && !allowedParents.isEmpty()) {
            allowedParentsJson = "[\"%s\"]".formatted(allowedParents.getFirst());
        }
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
                                  "allowedParentLevelIds": %s
                                }
                                """
                                        .formatted(name, code, depth, allowedParentsJson))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createUnit(UUID levelId, UUID parentId, String name, String code) throws Exception {
        String parentJson = parentId == null ? "null" : "\"%s\"".formatted(parentId);
        MvcResult result = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "levelId": "%s",
                                  "parentId": %s,
                                  "name": "%s",
                                  "code": "%s"
                                }
                                """
                                        .formatted(levelId, parentJson, name, code))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }
}
package com.aquasense.maintenance;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.inventory.application.CustodyStockLocationService;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MaintenanceWorkOrderEvidenceIntegrationTest extends PostgresIntegrationTest {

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

    @Autowired
    private CustodyStockLocationService custodyStockLocationService;

    private UUID tenantId;
    private UUID holderUserId;
    private UUID workOrderId;
    private UUID itemId;
    private UUID locationId;
    private UUID custodyLocationId;
    private UUID orgUnitId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Evidence Tenant", "TEN-EVD-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("evd-admin", "evd@example.com", "Evidence Admin");
        holderUserId = admin.getId();
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createLevel("Zone", "ZONE", 1);
        orgUnitId = createUnit(levelId, "North", "NORTH");
        locationId = createLocation(orgUnitId, "Store", "STORE");
        itemId = createItem("GSK-01", "Gasket", false);
        authenticateAsAdmin();
        try {
            custodyLocationId = custodyStockLocationService.ensureCustodyLocation(orgUnitId, holderUserId).getId();
        } finally {
            clearAuthentication();
        }

        UUID connectionId = createConnection(orgUnitId);
        UUID requestId = createRequest(connectionId);
        workOrderId = createWorkOrder(requestId);
        assignWorkOrder(workOrderId, holderUserId);

        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": "10.000"
                                }
                                """
                                        .formatted(itemId, locationId))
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
                                  "quantity": 10
                                }
                                """
                                        .formatted(itemId, locationId, custodyLocationId))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    @Test
    void issuesPartsFromCustodyWithoutTouchingWarehouse() throws Exception {
        mockMvc.perform(post("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "evd-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inspectionNotes": "Used held gasket",
                                  "partsUsed": [{
                                    "inventoryItemId": "%s",
                                    "stockLocationId": "%s",
                                    "quantity": "3.000"
                                  }]
                                }
                                """
                                        .formatted(itemId, custodyLocationId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        MvcResult balances = mockMvc.perform(get("/api/v1/inventory/balances")
                        .queryParam("inventoryItemId", itemId.toString())
                        .queryParam("stockLocationId", custodyLocationId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode custody = objectMapper
                .readTree(balances.getResponse().getContentAsString())
                .get("content")
                .get(0);
        assertThat(new java.math.BigDecimal(custody.get("quantityOnHand").asText()))
                .isEqualByComparingTo(new java.math.BigDecimal("7"));

        MvcResult warehouse = mockMvc.perform(get("/api/v1/inventory/balances")
                        .queryParam("inventoryItemId", itemId.toString())
                        .queryParam("stockLocationId", locationId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(new java.math.BigDecimal(objectMapper
                        .readTree(warehouse.getResponse().getContentAsString())
                        .get("content")
                        .get(0)
                        .get("quantityOnHand")
                        .asText()))
                .isEqualByComparingTo(java.math.BigDecimal.ZERO);
    }

    @Test
    void workOrderCompletionAloneDoesNotRegisterCustomerMaterials() throws Exception {
        mockMvc.perform(post("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "evd-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "partsUsed": [{
                                    "inventoryItemId": "%s",
                                    "stockLocationId": "%s",
                                    "quantity": "1.000"
                                  }]
                                }
                                """
                                        .formatted(itemId, custodyLocationId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                        "/api/v1/maintenance/work-orders/{id}/status", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "evd-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}")
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult materials = mockMvc.perform(get("/api/v1/inventory/customer-materials")
                        .queryParam("page", "0")
                        .queryParam("size", "20")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "evd-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content = objectMapper.readTree(materials.getResponse().getContentAsString()).get("content");
        assertThat(content).isEmpty();
    }

    @Test
    void recordsEvidenceWithPartsAndPhotos() throws Exception {
        mockMvc.perform(post("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "evd-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inspectionNotes": "Seal replaced",
                                  "installationDetails": "Old gasket removed",
                                  "photos": [{"storageUri": "s3://evidence/photo-1.jpg", "caption": "Before"}],
                                  "partsUsed": [{
                                    "inventoryItemId": "%s",
                                    "stockLocationId": "%s",
                                    "quantity": "1.000",
                                    "notes": "One gasket"
                                  }]
                                }
                                """
                                        .formatted(itemId, custodyLocationId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        MvcResult list = mockMvc.perform(get("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rows = objectMapper.readTree(list.getResponse().getContentAsString());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("partsUsed")).hasSize(1);
        assertThat(rows.get(0).get("partsUsed").get(0).get("stockMovementId").isNull()).isFalse();
        assertThat(rows.get(0).get("partsUsed").get(0).get("itemCode").asText()).isEqualTo("GSK-01");
        assertThat(rows.get(0).get("partsUsed").get(0).get("itemName").asText()).isEqualTo("Gasket");
        assertThat(rows.get(0).get("photos")).hasSize(1);

        JsonNode balance = firstBalance(custodyLocationId);
        assertThat(new java.math.BigDecimal(balance.get("quantityOnHand").asText()))
                .isEqualByComparingTo(new java.math.BigDecimal("9"));
    }

    @Test
    void rejectsWarehouseIssueOnWorkOrderEvidence() throws Exception {
        mockMvc.perform(post("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "evd-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "partsUsed": [{
                                    "inventoryItemId": "%s",
                                    "stockLocationId": "%s",
                                    "quantity": "1.000"
                                  }]
                                }
                                """
                                        .formatted(itemId, locationId))
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsPartsFromAnotherHoldersCustody() throws Exception {
        var other = userIdentityService.findOrCreate("evd-other", "evd-other@example.com", "Other Holder");
        tenantMembershipService.grantMembership(tenantId, other.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        authenticateAsAdmin();
        UUID otherCustodyId;
        try {
            otherCustodyId = custodyStockLocationService
                    .ensureCustodyLocation(orgUnitId, other.getId())
                    .getId();
        } finally {
            clearAuthentication();
        }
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
                                  "quantity": 2
                                }
                                """
                                        .formatted(itemId, custodyLocationId, otherCustodyId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "evd-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "partsUsed": [{
                                    "inventoryItemId": "%s",
                                    "stockLocationId": "%s",
                                    "quantity": "1.000"
                                  }]
                                }
                                """
                                        .formatted(itemId, otherCustodyId))
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    private JsonNode firstBalance(UUID locId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/inventory/balances")
                        .queryParam("inventoryItemId", itemId.toString())
                        .queryParam("stockLocationId", locId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("content").get(0);
    }

    private UUID createLevel(String name, String code, int depth) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"name":"%s","code":"%s","depth":%d,"allowedParentLevelIds":[]}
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
                                {"name":"%s","code":"%s","levelId":"%s","status":"ACTIVE"}
                                """
                                        .formatted(name, code, levelId))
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
                                {"organizationUnitId":"%s","name":"%s","code":"%s"}
                                """
                                        .formatted(orgUnitId, name, code))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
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

    private UUID createConnection(UUID orgUnitId) throws Exception {
        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerNumber":"CUS-EVD","customerType":"INDIVIDUAL","fullName":"Ev Customer"}
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID customerId = UUID.fromString(
                objectMapper.readTree(customer.getResponse().getContentAsString()).get("id").asText());
        MvcResult accounts = mockMvc.perform(get("/api/v1/customers/{id}/accounts", customerId)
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
                        .content(
                                """
                                {
                                  "customerId":"%s",
                                  "accountId":"%s",
                                  "organizationUnitId":"%s",
                                  "connectionNumber":"CONN-EVD",
                                  "serviceType":"POTABLE_WATER",
                                  "serviceAddress":"1 Main"
                                }
                                """
                                        .formatted(customerId, accountId, orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(connection.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createRequest(UUID connectionId) throws Exception {
        MvcResult request = mockMvc.perform(post("/api/v1/maintenance/requests")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "serviceConnectionId":"%s",
                                  "issueType":"REPAIR",
                                  "description":"Fix leak",
                                  "priority":"NORMAL"
                                }
                                """
                                        .formatted(connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(request.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createWorkOrder(UUID requestId) throws Exception {
        MvcResult wo = mockMvc.perform(post("/api/v1/maintenance/work-orders")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maintenanceRequestId":"%s"}
                                """
                                .formatted(requestId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(wo.getResponse().getContentAsString()).get("id").asText());
    }

    private void assignWorkOrder(UUID orderId, UUID assigneeId) throws Exception {
        mockMvc.perform(patch("/api/v1/maintenance/work-orders/{id}/assignment", orderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assignedTo":"%s"}
                                """
                                .formatted(assigneeId))
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    private void authenticateAsAdmin() {
        TenantContext.setTenantId(tenantId);
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated("evd-admin", null, java.util.List.of()));
    }

    private void clearAuthentication() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }
}
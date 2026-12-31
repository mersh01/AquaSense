package com.aquasense.inventory;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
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

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MaterialRequestWorkOrderValidationIntegrationTest extends PostgresIntegrationTest {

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
    private UUID recipientUserId;
    private UUID otherUserId;
    private UUID itemId;
    private UUID locationId;
    private UUID orgUnitId;
    private UUID otherUnitId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("WO Material Tenant", "TEN-WOM-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        recipientUserId = userIdentityService
                .findOrCreate("wom-recipient", "wom-recipient@example.com", "WO Recipient")
                .getId();
        otherUserId = userIdentityService
                .findOrCreate("wom-other", "wom-other@example.com", "WO Other")
                .getId();
        UUID approverId = userIdentityService
                .findOrCreate("wom-approver", "wom-approver@example.com", "WO Approver")
                .getId();
        tenantMembershipService.grantMembership(tenantId, recipientUserId, AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, otherUserId, AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, approverId, AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createLevel("Utility", "UTILITY", 1);
        orgUnitId = createUnit(levelId, "Stores", "STORES");
        otherUnitId = createUnit(levelId, "North", "NORTH");
        locationId = createLocation(orgUnitId, "Main Store", "LOC-WOM");
        itemId = createItem("PART-WOM", "Gasket");
        receiptStock(itemId, locationId, 20);
    }

    @Test
    void customerWorkOrderPurposeRequiresWorkOrder() throws Exception {
        submit("CUSTOMER_WORK_ORDER", null, orgUnitId).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnknownWorkOrder() throws Exception {
        submit("CUSTOMER_WORK_ORDER", UUID.randomUUID(), orgUnitId).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsWorkOrderFromAnotherOrganizationUnit() throws Exception {
        UUID workOrderId = createAssignedWorkOrder(otherUnitId, recipientUserId);
        submit("CUSTOMER_WORK_ORDER", workOrderId, orgUnitId).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsWorkOrderAssignedToSomeoneElse() throws Exception {
        UUID workOrderId = createAssignedWorkOrder(orgUnitId, otherUserId);
        submit("CUSTOMER_WORK_ORDER", workOrderId, orgUnitId).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsClosedWorkOrder() throws Exception {
        UUID workOrderId = createAssignedWorkOrder(orgUnitId, recipientUserId);
        mockMvc.perform(patch("/api/v1/maintenance/work-orders/{id}/status", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}")
                        .with(csrf()))
                .andExpect(status().isOk());
        submit("CUSTOMER_WORK_ORDER", workOrderId, orgUnitId).andExpect(status().isBadRequest());
    }

    @Test
    void acceptsOpenWorkOrderAssignedToRecipient() throws Exception {
        UUID workOrderId = createAssignedWorkOrder(orgUnitId, recipientUserId);
        MvcResult created = submit("CUSTOMER_WORK_ORDER", workOrderId, orgUnitId)
                .andExpect(status().isCreated())
                .andReturn();
        var body = objectMapper.readTree(created.getResponse().getContentAsString());
        assertThat(body.get("request").get("itemSummary").asText()).contains("PART-WOM").contains("Gasket");
        assertThat(body.get("request").get("workOrderNumber").asText()).matches("WO-\\d{4}-\\d{5}");

        MvcResult listed = mockMvc.perform(get("/api/v1/inventory/material-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-recipient"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        var rows = objectMapper.readTree(listed.getResponse().getContentAsString()).get("content");
        assertThat(rows.get(0).get("itemSummary").asText()).contains("PART-WOM · Gasket");
        assertThat(rows.get(0).get("workOrderNumber").asText()).matches("WO-\\d{4}-\\d{5}");
    }

    @Test
    void listsOnlyTheCallersOpenWorkOrdersForTheSelectedUnit() throws Exception {
        UUID openId = createAssignedWorkOrder(orgUnitId, recipientUserId);
        createAssignedWorkOrder(otherUnitId, recipientUserId);
        createAssignedWorkOrder(orgUnitId, otherUserId);
        UUID closedId = createAssignedWorkOrder(orgUnitId, recipientUserId);
        mockMvc.perform(patch("/api/v1/maintenance/work-orders/{id}/status", closedId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}")
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult listed = mockMvc.perform(get("/api/v1/inventory/material-requests/open-work-orders")
                        .param("organizationUnitId", orgUnitId.toString())
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-recipient"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        var rows = objectMapper.readTree(listed.getResponse().getContentAsString());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("id").asText()).isEqualTo(openId.toString());
        assertThat(rows.get(0).get("number").asText()).matches("WO-\\d{4}-\\d{5}");
        assertThat(rows.get(0).get("issueType").asText()).isEqualTo("REPAIR");
    }

    private org.springframework.test.web.servlet.ResultActions submit(
            String purpose, UUID workOrderId, UUID organizationUnitId) throws Exception {
        String workOrderJson = workOrderId == null ? "null" : "\"%s\"".formatted(workOrderId);
        return mockMvc.perform(post("/api/v1/inventory/material-requests")
                .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-recipient"))
                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                        """
                        {
                          "recipientUserId": "%s",
                          "sourceStockLocationId": "%s",
                          "organizationUnitId": "%s",
                          "purpose": "%s",
                          "workOrderId": %s,
                          "lines": [{ "inventoryItemId": "%s", "requestedQuantity": 1 }]
                        }
                        """
                                .formatted(
                                        recipientUserId,
                                        locationId,
                                        organizationUnitId,
                                        purpose,
                                        workOrderJson,
                                        itemId))
                .with(csrf()));
    }

    private UUID createAssignedWorkOrder(UUID organizationUnitId, UUID assigneeId) throws Exception {
        UUID connectionId = createConnection(organizationUnitId);
        MvcResult request = mockMvc.perform(post("/api/v1/maintenance/requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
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
        UUID requestId = UUID.fromString(
                objectMapper.readTree(request.getResponse().getContentAsString()).get("id").asText());
        MvcResult workOrder = mockMvc.perform(post("/api/v1/maintenance/work-orders")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maintenanceRequestId":"%s"}
                                """
                                .formatted(requestId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID workOrderId = UUID.fromString(
                objectMapper.readTree(workOrder.getResponse().getContentAsString()).get("id").asText());
        mockMvc.perform(patch("/api/v1/maintenance/work-orders/{id}/assignment", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assignedTo":"%s"}
                                """
                                .formatted(assigneeId))
                        .with(csrf()))
                .andExpect(status().isOk());
        return workOrderId;
    }

    private UUID createConnection(UUID organizationUnitId) throws Exception {
        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerNumber":"CUS-WOM-%s","customerType":"INDIVIDUAL","fullName":"WO Customer"}
                                """
                                .formatted(UUID.randomUUID().toString().substring(0, 8)))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID customerId = UUID.fromString(
                objectMapper.readTree(customer.getResponse().getContentAsString()).get("id").asText());
        MvcResult accounts = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/api/v1/customers/{id}/accounts", customerId)
                                .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());
        MvcResult connection = mockMvc.perform(post("/api/v1/service-connections")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "customerId":"%s",
                                  "accountId":"%s",
                                  "organizationUnitId":"%s",
                                  "connectionNumber":"CONN-WOM-%s",
                                  "serviceType":"POTABLE_WATER",
                                  "serviceAddress":"1 Main"
                                }
                                """
                                        .formatted(
                                                customerId,
                                                accountId,
                                                organizationUnitId,
                                                UUID.randomUUID().toString().substring(0, 8)))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(connection.getResponse().getContentAsString()).get("id").asText());
    }

    private void receiptStock(UUID inventoryItemId, UUID stockLocationId, int quantity) throws Exception {
        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": %d
                                }
                                """
                                        .formatted(inventoryItemId, stockLocationId, quantity))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    private UUID createItem(String code, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "itemCode": "%s",
                                  "name": "%s",
                                  "category": "SPARE",
                                  "unitOfMeasure": "EACH",
                                  "tracksSerial": false
                                }
                                """
                                        .formatted(code, name))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createLocation(UUID organizationUnitId, String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/locations")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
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
                                        .formatted(organizationUnitId, name, code))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createLevel(String name, String code, int depth) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "wom-approver"))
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
}

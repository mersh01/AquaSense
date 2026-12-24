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
class MaterialRequestIntegrationTest extends PostgresIntegrationTest {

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
    private UUID requesterUserId;
    private UUID approverUserId;
    private UUID recipientUserId;
    private UUID itemId;
    private UUID locationId;
    private UUID orgUnitId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Material Tenant", "TEN-MAT-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        requesterUserId = userIdentityService
                .findOrCreate("mat-requester", "mat-requester@example.com", "Material Requester")
                .getId();
        approverUserId = userIdentityService
                .findOrCreate("mat-approver", "mat-approver@example.com", "Material Approver")
                .getId();
        recipientUserId = userIdentityService
                .findOrCreate("mat-recipient", "mat-recipient@example.com", "Material Recipient")
                .getId();
        tenantMembershipService.grantMembership(tenantId, requesterUserId, AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, approverUserId, AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, recipientUserId, AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createLevel("Utility", "UTILITY", 1, null);
        orgUnitId = createUnit(levelId, null, "Stores", "STORES");
        locationId = createLocation(orgUnitId, "Main Store", "LOC-MAIN");
        itemId = createItem("PART-MAT", "Gasket", false);
        receiptStock(itemId, locationId, 50);
    }

    @Test
    void approvalReservesStockAndBlocksSelfApproval() throws Exception {
        UUID requestId = submitRequest(10, "key-one");

        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/approve", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-requester"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(csrf()))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/approve", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(csrf()))
                .andExpect(status().isOk());

        JsonNode balance = firstBalance(locationId);
        assertThat(new BigDecimal(balance.get("quantityOnHand").asText())).isEqualByComparingTo("50");
        assertThat(new BigDecimal(balance.get("quantityReserved").asText())).isEqualByComparingTo("10");

        mockMvc.perform(post("/api/v1/inventory/movements/issue")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 45
                                }
                                """
                                        .formatted(itemId, locationId))
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void handoverReceivePartialAndReturnMovesStockBetweenStoreAndCustody() throws Exception {
        userIdentityService.findOrCreate("mat-storekeeper", "store@example.com", "Storekeeper");
        tenantMembershipService.grantMembership(
                tenantId,
                userIdentityService.findOrCreate("mat-storekeeper", "store@example.com", "Storekeeper").getId(),
                AuthorizationService.ROLE_TENANT_ADMIN);

        UUID requestId = submitRequest(20, "flow-" + UUID.randomUUID());
        approveRequest(requestId);
        UUID lineId = firstLineId(requestId);

        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/hand-over", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-storekeeper"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "lines": [ { "lineId": "%s", "handedQuantity": 20 } ]
                                }
                                """
                                        .formatted(lineId))
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/receive", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-recipient"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "lines": [ { "lineId": "%s", "receivedQuantity": 15 } ]
                                }
                                """
                                        .formatted(lineId))
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult holdings = mockMvc.perform(get("/api/v1/inventory/material-holdings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-recipient"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode holdingLines = objectMapper.readTree(holdings.getResponse().getContentAsString())
                .get("quantityHoldings");
        assertThat(holdingLines.size()).isEqualTo(1);
        assertThat(new BigDecimal(holdingLines.get(0).get("quantityOnHand").asText()))
                .isEqualByComparingTo("15");

        mockMvc.perform(get("/api/v1/inventory/material-requests/{id}/events", requestId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(objectMapper.readTree(result.getResponse().getContentAsString())
                        .get("totalElements").asInt()).isGreaterThanOrEqualTo(4));

        JsonNode warehouseBalance = firstBalance(locationId);
        assertThat(new BigDecimal(warehouseBalance.get("quantityOnHand").asText())).isEqualByComparingTo("35");
        assertThat(new BigDecimal(warehouseBalance.get("quantityReserved").asText())).isEqualByComparingTo("5");

        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/return", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-storekeeper"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "lines": [ { "lineId": "%s", "returnedQuantity": 5 } ]
                                }
                                """
                                        .formatted(lineId))
                        .with(csrf()))
                .andExpect(status().isOk());

        warehouseBalance = firstBalance(locationId);
        assertThat(new BigDecimal(warehouseBalance.get("quantityOnHand").asText())).isEqualByComparingTo("40");
        assertThat(new BigDecimal(warehouseBalance.get("quantityReserved").asText())).isEqualByComparingTo("5");
    }

    @Test
    void idempotentSubmissionReturnsSameRequest() throws Exception {
        String key = "idem-" + UUID.randomUUID();
        UUID first = submitRequest(5, key);
        UUID second = submitRequest(5, key);
        assertThat(second).isEqualTo(first);
    }

    private void approveRequest(UUID requestId) throws Exception {
        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/approve", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    private UUID firstLineId(UUID requestId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/inventory/material-requests/{id}", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("lines")
                .get(0)
                .get("id")
                .asText());
    }

    private UUID submitRequest(int quantity, String idempotencyKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/material-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-requester"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "recipientUserId": "%s",
                                  "sourceStockLocationId": "%s",
                                  "organizationUnitId": "%s",
                                  "purpose": "INTERNAL",
                                  "idempotencyKey": "%s",
                                  "lines": [
                                    {
                                      "inventoryItemId": "%s",
                                      "requestedQuantity": %d
                                    }
                                  ]
                                }
                                """
                                        .formatted(
                                                recipientUserId,
                                                locationId,
                                                orgUnitId,
                                                idempotencyKey,
                                                itemId,
                                                quantity))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("request")
                .get("id")
                .asText());
    }

    private void receiptStock(UUID inventoryItemId, UUID stockLocationId, int quantity) throws Exception {
        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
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

    private JsonNode firstBalance(UUID stockLocationId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/inventory/balances")
                        .queryParam("stockLocationId", stockLocationId.toString())
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode page = objectMapper.readTree(result.getResponse().getContentAsString());
        return page.get("content").get(0);
    }

    private UUID createItem(String code, String name, boolean tracksSerial) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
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

    private UUID createLocation(UUID organizationUnitId, String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/locations")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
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

    private UUID createLevel(String name, String code, int depth, java.util.List<UUID> allowedParents)
            throws Exception {
        String allowedParentsJson = "null";
        if (allowedParents != null && !allowedParents.isEmpty()) {
            allowedParentsJson = "[\"%s\"]".formatted(allowedParents.getFirst());
        }
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "mat-approver"))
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
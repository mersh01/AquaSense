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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "aquasense.security.dev-users.enabled=false")
class MaterialRequestGovernanceIntegrationTest extends PostgresIntegrationTest {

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
    private UUID orgUnitId;
    private UUID locationId;
    private UUID itemId;
    private UUID techUserId;
    private UUID peerUserId;
    private UUID supervisorUserId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Gov Tenant", "TEN-GOV-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        supervisorUserId = userIdentityService
                .findOrCreate("gov-supervisor", "gov-supervisor@example.com", "Gov Supervisor")
                .getId();
        techUserId = userIdentityService.findOrCreate("gov-tech", "gov-tech@example.com", "Gov Tech").getId();
        peerUserId = userIdentityService.findOrCreate("gov-peer", "gov-peer@example.com", "Gov Peer").getId();

        tenantMembershipService.grantMembership(tenantId, supervisorUserId, AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, techUserId, AuthorizationService.ROLE_TENANT_MEMBER);
        tenantMembershipService.grantMembership(tenantId, peerUserId, AuthorizationService.ROLE_TENANT_MEMBER);

        UUID levelId = createLevel("Utility", "UTILITY", 1, null);
        orgUnitId = createUnit(levelId, null, "Stores", "STORES");
        locationId = createLocation(orgUnitId, "Main Store", "LOC-MAIN");
        itemId = createItem("PART-GOV", "Gasket", false);
        receiptStock(itemId, locationId, 100);
    }

    @Test
    void tenantMemberSubmitsForSelfAndCannotSeePeersRequests() throws Exception {
        UUID requestId = submitAs("gov-tech", techUserId, "gov-self");

        mockMvc.perform(get("/api/v1/inventory/material-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-tech"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString()).get("content");
                    assertThat(content).hasSize(1);
                    assertThat(content.get(0).get("id").asText()).isEqualTo(requestId.toString());
                });

        mockMvc.perform(get("/api/v1/inventory/material-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-peer"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString()).get("content");
                    assertThat(content).isEmpty();
                });

        mockMvc.perform(post("/api/v1/inventory/material-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-tech"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "recipientUserId": "%s",
                                  "sourceStockLocationId": "%s",
                                  "organizationUnitId": "%s",
                                  "purpose": "INTERNAL",
                                  "lines": [ { "inventoryItemId": "%s", "requestedQuantity": 1 } ]
                                }
                                """
                                        .formatted(peerUserId, locationId, orgUnitId, itemId))
                        .with(csrf()))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/inventory/material-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "recipientUserId": "%s",
                                  "sourceStockLocationId": "%s",
                                  "organizationUnitId": "%s",
                                  "purpose": "INTERNAL",
                                  "lines": [ { "inventoryItemId": "%s", "requestedQuantity": 1 } ]
                                }
                                """
                                        .formatted(techUserId, locationId, orgUnitId, itemId))
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void warehouseDirectIssueBlockedWithoutMaterialRequest() throws Exception {
        mockMvc.perform(post("/api/v1/inventory/movements/issue")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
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
                                        .formatted(itemId, locationId))
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void recipientCannotApproveMaterialRequest() throws Exception {
        UUID requestId = submitAs("gov-supervisor", supervisorUserId, "gov-recipient-approve");

        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/approve", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void participantCannotViewAnotherUsersHoldings() throws Exception {
        mockMvc.perform(get("/api/v1/inventory/material-holdings")
                        .param("holderUserId", supervisorUserId.toString())
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-tech"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isConflict());
    }

    @Test
    void storekeeperSeesTenantWideMaterialRequests() throws Exception {
        UUID requestId = submitAs("gov-tech", techUserId, "gov-store-view");
        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/approve", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/inventory/material-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString()).get("content");
                    assertThat(content).isNotEmpty();
                });
    }

    private UUID submitAs(String requesterPrincipal, UUID recipientUserId, String key) throws Exception {
        // Requests are always for the requester; recipientUserId is kept for call-site compatibility.
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/material-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, requesterPrincipal))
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
                                  "lines": [ { "inventoryItemId": "%s", "requestedQuantity": 2 } ]
                                }
                                """
                                        .formatted(recipientUserId, locationId, orgUnitId, key, itemId))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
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

    private UUID createItem(String code, String name, boolean tracksSerial) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "gov-supervisor"))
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
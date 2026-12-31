package com.aquasense.inventory;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.InventoryCustodyTestSupport;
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
@TestPropertySource(properties = "aquasense.security.dev-users.enabled=false")
class MaterialCustodyTransferIntegrationTest extends PostgresIntegrationTest {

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
    private UUID holderUserId;
    private UUID peerUserId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Transfer Tenant", "TEN-XFER-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        UUID supervisorUserId = userIdentityService
                .findOrCreate("xfer-supervisor", "xfer-supervisor@example.com", "Transfer Supervisor")
                .getId();
        holderUserId = userIdentityService.findOrCreate("xfer-holder", "xfer-holder@example.com", "Holder").getId();
        peerUserId = userIdentityService.findOrCreate("xfer-peer", "xfer-peer@example.com", "Peer").getId();

        tenantMembershipService.grantMembership(tenantId, supervisorUserId, AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, holderUserId, AuthorizationService.ROLE_TENANT_MEMBER);
        tenantMembershipService.grantMembership(tenantId, peerUserId, AuthorizationService.ROLE_TENANT_MEMBER);

        UUID levelId = createLevel("Utility", "UTILITY", 1);
        orgUnitId = createUnit(levelId, "Stores", "STORES");
        locationId = createLocation(orgUnitId, "Main Store", "LOC-MAIN");
        itemId = createItem("PART-XFER", "Coupling");
        receiptStock(itemId, locationId, 20);

        InventoryCustodyTestSupport.fundCustodyFromWarehouse(
                mockMvc,
                objectMapper,
                tenantId,
                "xfer-holder",
                "xfer-supervisor",
                "xfer-holder",
                holderUserId,
                orgUnitId,
                locationId,
                itemId,
                8,
                "xfer-fund");
    }

    @Test
    void recipientMustAcceptBeforeCustodyMoves() throws Exception {
        UUID transferId = submitTransfer(3);

        JsonNode holderHoldings = holdings("xfer-holder");
        assertThat(new BigDecimal(holderHoldings.get("quantityHoldings").get(0).get("quantityOnHand").asText()))
                .isEqualByComparingTo("8");
        assertThat(new BigDecimal(holderHoldings.get("quantityHoldings").get(0).get("quantityReserved").asText()))
                .isEqualByComparingTo("3");

        mockMvc.perform(post("/api/v1/inventory/material-transfers/{id}/accept", transferId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-holder"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/v1/inventory/material-transfers/{id}/accept", transferId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-peer"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk());

        holderHoldings = holdings("xfer-holder");
        assertThat(new BigDecimal(holderHoldings.get("quantityHoldings").get(0).get("quantityOnHand").asText()))
                .isEqualByComparingTo("5");
        JsonNode peerHoldings = holdings("xfer-peer");
        assertThat(new BigDecimal(peerHoldings.get("quantityHoldings").get(0).get("quantityOnHand").asText()))
                .isEqualByComparingTo("3");

        mockMvc.perform(post("/api/v1/inventory/material-holdings/return")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-peer"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "warehouseLocationId": "%s",
                                  "inventoryItemId": "%s",
                                  "quantity": 3
                                }
                                """
                                        .formatted(locationId, itemId))
                        .with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/inventory/material-holdings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-peer"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(objectMapper
                                .readTree(result.getResponse().getContentAsString())
                                .get("quantityHoldings"))
                        .isEmpty());
    }

    @Test
    void senderCanCancelPendingTransfer() throws Exception {
        UUID transferId = submitTransfer(2);
        mockMvc.perform(post("/api/v1/inventory/material-transfers/{id}/cancel", transferId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-holder"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk());
        JsonNode holderHoldings = holdings("xfer-holder");
        assertThat(new BigDecimal(holderHoldings.get("quantityHoldings").get(0).get("quantityReserved").asText()))
                .isEqualByComparingTo("0");
    }

    @Test
    void cannotTransferMoreThanAvailableCustody() throws Exception {
        mockMvc.perform(post("/api/v1/inventory/material-transfers")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-holder"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "toUserId": "%s",
                                  "lines": [ { "inventoryItemId": "%s", "quantity": 9 } ]
                                }
                                """
                                        .formatted(peerUserId, itemId))
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void recipientRejectReleasesReservation() throws Exception {
        UUID transferId = submitTransfer(2);
        mockMvc.perform(post("/api/v1/inventory/material-transfers/{id}/reject", transferId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-peer"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Not needed\"}")
                        .with(csrf()))
                .andExpect(status().isOk());

        JsonNode holderHoldings = holdings("xfer-holder");
        assertThat(new BigDecimal(holderHoldings.get("quantityHoldings").get(0).get("quantityReserved").asText()))
                .isEqualByComparingTo("0");
        mockMvc.perform(get("/api/v1/inventory/material-holdings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-peer"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(result -> assertThat(objectMapper
                                .readTree(result.getResponse().getContentAsString())
                                .get("quantityHoldings"))
                        .isEmpty());
    }

    private UUID submitTransfer(int quantity) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/material-transfers")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-holder"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "toUserId": "%s",
                                  "lines": [ { "inventoryItemId": "%s", "quantity": %d } ]
                                }
                                """
                                        .formatted(peerUserId, itemId, quantity))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("transfer")
                .get("id")
                .asText());
    }

    private JsonNode holdings(String principal) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/inventory/material-holdings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, principal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void receiptStock(UUID inventoryItemId, UUID stockLocationId, int quantity) throws Exception {
        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-supervisor"))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-supervisor"))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-supervisor"))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-supervisor"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "%s",
                                  "code": "%s",
                                  "depth": %d,
                                  "allowedParentLevelIds": null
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "xfer-supervisor"))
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

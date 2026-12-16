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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StockCountVarianceIntegrationTest extends PostgresIntegrationTest {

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
    private UUID itemId;
    private UUID locationId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Count Tenant", "TEN-CNT-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var counter = userIdentityService.findOrCreate("stock-counter", "counter@example.com", "Stock Counter");
        var approver = userIdentityService.findOrCreate("stock-approver", "approver@example.com", "Stock Approver");
        tenantMembershipService.grantMembership(tenantId, counter.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, approver.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createLevel("Utility", "UTILITY", 1);
        UUID orgUnit = createUnit(levelId, "Stores", "STORES");
        locationId = createLocation(orgUnit, "Main Store", "MAIN");
        itemId = createItem("PART-CNT", "Washer", false);

        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "stock-counter"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"inventoryItemId":"%s","stockLocationId":"%s","quantity":"5.000"}
                                """
                                        .formatted(itemId, locationId))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    @Test
    void approvedVarianceProducesAdjustmentMovement() throws Exception {
        MvcResult session = mockMvc.perform(post("/api/v1/inventory/stock-counts")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "stock-counter"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"stockLocationId":"%s"}
                                """
                                .formatted(locationId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID sessionId = UUID.fromString(
                objectMapper.readTree(session.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/inventory/stock-counts/{id}/lines", sessionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "stock-counter"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"inventoryItemId":"%s","countedQuantity":"4.000"}
                                """
                                        .formatted(itemId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/inventory/stock-counts/{id}/submit", sessionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "stock-counter"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult detail = mockMvc.perform(get("/api/v1/inventory/stock-counts/{id}", sessionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "stock-counter"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID lineId = UUID.fromString(objectMapper
                .readTree(detail.getResponse().getContentAsString())
                .get("lines")
                .get(0)
                .get("id")
                .asText());

        mockMvc.perform(post("/api/v1/inventory/stock-counts/{sid}/lines/{lid}/approve", sessionId, lineId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "stock-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk());

        JsonNode balance = firstBalance(locationId);
        assertThat(new java.math.BigDecimal(balance.get("quantityOnHand").asText()))
                .isEqualByComparingTo(new java.math.BigDecimal("4.000"));

        MvcResult detailAfter = mockMvc.perform(get("/api/v1/inventory/stock-counts/{id}", sessionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "stock-approver"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(detailAfter.getResponse().getContentAsString())
                        .get("session")
                        .get("status")
                        .asText())
                .isEqualTo("CLOSED");
        assertThat(objectMapper
                        .readTree(detailAfter.getResponse().getContentAsString())
                        .get("lines")
                        .get(0)
                        .get("adjustmentMovementId")
                        .isNull())
                .isFalse();
    }

    private JsonNode firstBalance(UUID locId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/inventory/balances")
                        .queryParam("stockLocationId", locId.toString())
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "stock-approver"))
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
}
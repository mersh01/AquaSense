package com.aquasense.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Moves quantity stock from a warehouse into a user's custody through the material-request flow. */
public final class InventoryCustodyTestSupport {

    private InventoryCustodyTestSupport() {}

    public static UUID fundCustodyFromWarehouse(
            MockMvc mockMvc,
            ObjectMapper objectMapper,
            UUID tenantId,
            String requesterPrincipal,
            String approverPrincipal,
            String recipientPrincipal,
            UUID recipientUserId,
            UUID organizationUnitId,
            UUID warehouseLocationId,
            UUID inventoryItemId,
            int quantity,
            String idempotencyKey)
            throws Exception {
        MvcResult submit = mockMvc.perform(post("/api/v1/inventory/material-requests")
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
                                  "lines": [ { "inventoryItemId": "%s", "requestedQuantity": %d } ]
                                }
                                """
                                        .formatted(
                                                recipientUserId,
                                                warehouseLocationId,
                                                organizationUnitId,
                                                idempotencyKey,
                                                inventoryItemId,
                                                quantity))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode detail = objectMapper.readTree(submit.getResponse().getContentAsString());
        UUID requestId = UUID.fromString(detail.get("request").get("id").asText());
        UUID lineId = UUID.fromString(detail.get("lines").get(0).get("id").asText());

        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/approve", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, approverPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/hand-over", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, approverPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"lines": [ { "lineId": "%s", "handedQuantity": %d } ]}
                                """
                                        .formatted(lineId, quantity))
                        .with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/inventory/material-requests/{id}/receive", requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, recipientPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"lines": [ { "lineId": "%s", "receivedQuantity": %d } ]}
                                """
                                        .formatted(lineId, quantity))
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult holdings = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/api/v1/inventory/material-holdings")
                                .with(TenantTestAuthentication.memberOfTenantAs(tenantId, recipientPrincipal))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode custodyLocationId = objectMapper.readTree(holdings.getResponse().getContentAsString()).get("custodyStockLocationId");
        return UUID.fromString(custodyLocationId.asText());
    }
}
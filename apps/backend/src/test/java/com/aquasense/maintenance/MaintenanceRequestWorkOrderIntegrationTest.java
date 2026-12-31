package com.aquasense.maintenance;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MaintenanceRequestWorkOrderIntegrationTest extends PostgresIntegrationTest {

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
    private UUID connectionId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Maint Tenant", "TEN-MNT-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("maint-admin", "maint@example.com", "Maint Admin");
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
                                  "customerNumber": "CUS-MNT",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Maint Customer"
                                }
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
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "accountId": "%s",
                                  "organizationUnitId": "%s",
                                  "connectionNumber": "CONN-MNT",
                                  "serviceType": "POTABLE_WATER",
                                  "serviceAddress": "123 Main"
                                }
                                """,
                                customerId, accountId, orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        connectionId = UUID.fromString(
                objectMapper.readTree(connection.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    void createsRequestWorkOrderAndRecordsStatusHistory() throws Exception {
        MvcResult request = mockMvc.perform(post("/api/v1/maintenance/requests")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "serviceConnectionId": "%s",
                                  "issueType": "LEAK",
                                  "description": "Suspected leak at meter",
                                  "priority": "HIGH"
                                }
                                """
                                        .formatted(connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID requestId = UUID.fromString(
                objectMapper.readTree(request.getResponse().getContentAsString()).get("id").asText());

        MvcResult workOrder = mockMvc.perform(post("/api/v1/maintenance/work-orders")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"maintenanceRequestId": "%s", "notes": "Dispatch crew"}
                                """
                                        .formatted(requestId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode created = objectMapper.readTree(workOrder.getResponse().getContentAsString());
        UUID workOrderId = UUID.fromString(created.get("id").asText());
        assertThat(created.get("number").asText()).matches("WO-\\d{4}-\\d{5}");
        assertThat(created.get("issueType").asText()).isEqualTo("LEAK");
        assertThat(created.get("connectionAddress").asText()).isEqualTo("123 Main");

        mockMvc.perform(post("/api/v1/maintenance/requests")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "serviceConnectionId": "%s",
                                  "issueType": "BROKEN_PIPE",
                                  "description": "Unknown issue",
                                  "priority": "NORMAL"
                                }
                                """
                                        .formatted(connectionId))
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/v1/maintenance/work-orders/{id}/status", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "IN_PROGRESS", "notes": "Technician en route"}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult history = mockMvc.perform(get("/api/v1/maintenance/work-orders/{id}/status-history", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rows = objectMapper.readTree(history.getResponse().getContentAsString());
        assertThat(rows).hasSizeGreaterThanOrEqualTo(2);
        assertThat(rows.get(rows.size() - 1).get("toStatus").asText()).isEqualTo("IN_PROGRESS");

        MvcResult updatedRequest = mockMvc.perform(get("/api/v1/maintenance/requests/{id}", requestId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(updatedRequest.getResponse().getContentAsString())
                        .get("status")
                        .asText())
                .isEqualTo("IN_PROGRESS");
    }
}
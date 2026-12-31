package com.aquasense.helpdesk;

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
class SupportTicketIntegrationTest extends PostgresIntegrationTest {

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
    private UUID customerId;
    private UUID connectionId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Support Tenant", "TEN-SUP-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("sup-admin", "sup@example.com", "Support Admin");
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
                                  "customerNumber": "CUS-SUP",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Support Customer"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        customerId = UUID.fromString(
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
                                  "connectionNumber": "CONN-SUP",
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
    void createsAndListsSupportTicket() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/support/tickets")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "serviceConnectionId": "%s",
                                  "category": "BILLING",
                                  "subject": "Invoice question",
                                  "description": "Need clarification on last bill",
                                  "priority": "NORMAL"
                                }
                                """,
                                customerId, connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode ticket = objectMapper.readTree(created.getResponse().getContentAsString());
        assertThat(ticket.get("ticketNumber").asText()).startsWith("TKT-");
        assertThat(ticket.get("status").asText()).isEqualTo("OPEN");

        mockMvc.perform(get("/api/v1/support/tickets")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(result -> {
                    JsonNode page = objectMapper.readTree(result.getResponse().getContentAsString());
                    assertThat(page.get("content").size()).isEqualTo(1);
                });

        mockMvc.perform(post("/api/v1/support/tickets")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "serviceConnectionId": "%s",
                                  "category": "UNKNOWN",
                                  "subject": "Bad category",
                                  "description": "Should be rejected",
                                  "priority": "NORMAL"
                                }
                                """,
                                customerId, connectionId))
                        .with(csrf()))
                .andExpect(status().isBadRequest());
    }
}
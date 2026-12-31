package com.aquasense.customer;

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
class ServiceConnectionStatusChangeApprovalIntegrationTest extends PostgresIntegrationTest {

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
    private UUID connectionId;
    private String makerPrincipal = "conn-status-maker";
    private String checkerPrincipal = "conn-status-checker";

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create(
                        "Conn Status Appr",
                        "TEN-CSTAP-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        var maker = userIdentityService.findOrCreate(makerPrincipal, "maker-con@example.com", "Conn Maker");
        var checker = userIdentityService.findOrCreate(checkerPrincipal, "checker-con@example.com", "Conn Checker");
        tenantMembershipService.grantMembership(tenantId, maker.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, checker.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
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
        orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "settings": {
                                    "general": {
                                      "connectionStatusChangesRequireApproval": true
                                    }
                                  }
                                }
                                """))
                .andExpect(status().isOk());

        connectionId = registerConnection();
    }

    @Test
    void pendingStatusChangeDoesNotApplyUntilApproved() throws Exception {
        MvcResult patch = mockMvc.perform(patch("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SUSPENDED","notes":"Awaiting approval"}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode patchBody = objectMapper.readTree(patch.getResponse().getContentAsString());
        assertThat(patchBody.get("connection").get("status").asText()).isEqualTo("ACTIVE");
        assertThat(patchBody.get("pendingStatusChangeRequest").get("status").asText()).isEqualTo("PENDING");
        assertThat(patchBody.get("pendingStatusChangeRequest").get("connectionNumber").asText()).isEqualTo("SC-STA-1");

        JsonNode pending = objectMapper.readTree(mockMvc.perform(get("/api/v1/service-connections/status-change-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, checkerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(pending.get(0).get("connectionNumber").asText()).isEqualTo("SC-STA-1");

        UUID requestId = UUID.fromString(patchBody
                .get("pendingStatusChangeRequest")
                .get("id")
                .asText());

        MvcResult getConn = mockMvc.perform(get("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, checkerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(getConn.getResponse().getContentAsString())
                        .get("status")
                        .asText())
                .isEqualTo("ACTIVE");

        mockMvc.perform(post(
                                "/api/v1/service-connections/{id}/status-change-requests/{requestId}/approve",
                                connectionId,
                                requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, checkerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult after = mockMvc.perform(get("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, checkerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(after.getResponse().getContentAsString())
                        .get("status")
                        .asText())
                .isEqualTo("SUSPENDED");
    }

    @Test
    void checkerCanRejectPendingStatusChangeWithoutApplyingStatus() throws Exception {
        MvcResult patch = mockMvc.perform(patch("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SUSPENDED","notes":"Reject me"}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        UUID requestId = UUID.fromString(objectMapper
                .readTree(patch.getResponse().getContentAsString())
                .get("pendingStatusChangeRequest")
                .get("id")
                .asText());

        MvcResult rejected = mockMvc.perform(post(
                                "/api/v1/service-connections/{id}/status-change-requests/{requestId}/reject",
                                connectionId,
                                requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, checkerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Insufficient documentation"}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(objectMapper
                        .readTree(rejected.getResponse().getContentAsString())
                        .get("status")
                        .asText())
                .isEqualTo("REJECTED");

        MvcResult conn = mockMvc.perform(get("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, checkerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(conn.getResponse().getContentAsString()).get("status").asText())
                .isEqualTo("ACTIVE");
    }

    @Test
    void makerCannotApproveOwnStatusChangeRequest() throws Exception {
        MvcResult patch = mockMvc.perform(patch("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SUSPENDED","notes":"Self approval blocked"}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        UUID requestId = UUID.fromString(objectMapper
                .readTree(patch.getResponse().getContentAsString())
                .get("pendingStatusChangeRequest")
                .get("id")
                .asText());

        mockMvc.perform(post(
                                "/api/v1/service-connections/{id}/status-change-requests/{requestId}/approve",
                                connectionId,
                                requestId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isUnprocessableEntity());
    }

    private UUID registerConnection() throws Exception {
        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-STA-1",
                                  "customerType": "BUSINESS",
                                  "fullName": "Status Corp"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID customerId = UUID.fromString(objectMapper
                .readTree(customer.getResponse().getContentAsString())
                .get("id")
                .asText());

        MvcResult accounts = mockMvc.perform(get("/api/v1/customers/{id}/accounts", customerId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());

        MvcResult connection = mockMvc.perform(post("/api/v1/service-connections")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "accountId": "%s",
                                  "organizationUnitId": "%s",
                                  "connectionNumber": "SC-STA-1",
                                  "serviceType": "POTABLE_WATER",
                                  "serviceAddress": "Main St"
                                }
                                """,
                                customerId, accountId, orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(connection.getResponse().getContentAsString())
                .get("id")
                .asText());
    }
}
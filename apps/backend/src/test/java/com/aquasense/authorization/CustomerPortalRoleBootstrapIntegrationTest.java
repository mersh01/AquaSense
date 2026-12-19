package com.aquasense.authorization;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.authorization.infrastructure.RoleEntity;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerPortalRoleBootstrapIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Autowired
    private AuthorizationService authorizationService;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantId;
    private UUID portalUserId;
    private String portalPrincipal;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Portal Role Tenant", "TEN-CPR-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        authorizationService.bootstrapTenantRoles(tenantId);

        var portalUser = userIdentityService.findOrCreate("portal-role-user", "portalrole@example.com", "Portal Role User");
        portalUserId = portalUser.getId();
        portalPrincipal = "portal-role-user";
        tenantMembershipService.grantMembership(tenantId, portalUserId, AuthorizationService.ROLE_CUSTOMER_PORTAL);
    }

    @Test
    void customerPortalRoleIsBootstrappedWithSelfServicePermissionsOnly() {
        RoleEntity portalRole = authorizationService.listTenantRoles(tenantId).stream()
                .filter(role -> AuthorizationService.ROLE_CUSTOMER_PORTAL.equals(role.getCode()))
                .findFirst()
                .orElseThrow();
        assertThat(authorizationService.listRolePermissionCodes(tenantId, portalRole.getId()))
                .containsExactlyInAnyOrder(
                        "portal.account.self.read",
                        "portal.account.self.contact",
                        "portal.consumption.self.read",
                        "portal.invoice.self.read",
                        "portal.request.self.read",
                        "portal.request.self.create",
                        "support.ticket.self.read",
                        "support.ticket.self.create");
        assertThat(authorizationService.userHasPermission(portalUserId, tenantId, "portal.account.self.read"))
                .isTrue();
        assertThat(authorizationService.userHasPermission(portalUserId, tenantId, "customer.read"))
                .isFalse();
    }

    @Test
    void customerPortalRoleCanAccessPortalApisWhenLinkedToCustomer() throws Exception {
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
                                {"name":"Central","code":"CTR","levelId":"%s","status":"ACTIVE"}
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
                                {"customerNumber":"CUS-CPR-1","customerType":"INDIVIDUAL","fullName":"Portal Customer"}
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID customerId = UUID.fromString(
                objectMapper.readTree(customer.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/customers/{id}/user-links", customerId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"userId\": \"%s\"}", portalUserId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/me/portal/account")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk());
    }
}
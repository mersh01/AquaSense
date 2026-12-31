package com.aquasense.authorization;

import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.authorization.infrastructure.RoleRepository;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RolePermissionIntegrationTest extends PostgresIntegrationTest {

    private static final String SUBJECT = "oidc-subject-role-2001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Autowired
    private AuthorizationApi authorizationApi;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID tenantId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Role Tenant", "TEN-R-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var user = userIdentityService.findOrCreate(SUBJECT, "role-user@example.com", "Role User");
        userId = user.getId();
        tenantMembershipService.grantMembership(tenantId, userId);
    }

    @Test
  @WithMockUser(username = SUBJECT)
  void memberCanListOrganizationLevelsButCannotCreate() throws Exception {
        mockMvc.perform(get("/api/v1/organization-levels").header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/organization-levels")
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {"name":"Region","code":"REG","depth":1,"allowedParentLevelIds":[]}
                                """)
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
  @WithMockUser(username = SUBJECT)
  void mePermissionsReflectDefaultMemberRole() throws Exception {
        mockMvc.perform(get("/api/v1/users/me/permissions").header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isOk());
        assertThat(authorizationApi.resolvePermissionCodes(userId, tenantId)).contains("organization.read");
        assertThat(authorizationApi.resolvePermissionCodes(userId, tenantId)).doesNotContain("organization.manage");
    }

    @Test
    @WithMockUser(username = SUBJECT)
    void expiredRoleAssignmentsDoNotGrantPermissions() throws Exception {
        assertThat(authorizationApi.resolvePermissionCodes(userId, tenantId)).contains("organization.read");

        jdbcTemplate.update(
                """
                UPDATE user_roles
                SET valid_from = now() - interval '2 days', valid_until = now() - interval '1 minute'
                WHERE tenant_id = ? AND user_id = ?
                """,
                tenantId,
                userId);

        assertThat(authorizationApi.resolvePermissionCodes(userId, tenantId)).doesNotContain("organization.read");
        mockMvc.perform(get("/api/v1/users/me/permissions").header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath(
                                "$.permissionCodes")
                        .value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("organization.read"))));
        mockMvc.perform(get("/api/v1/organization-levels").header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void permissionCatalogIsReadableWhenAuthenticated() throws Exception {
        mockMvc.perform(get("/api/v1/permissions")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/permissions").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("reader")))
                .andExpect(status().isOk());
    }

    @Test
    void bootstrapCreatesDefaultTenantRoles() {
        assertThat(authorizationApi.resolvePermissionCodes(userId, tenantId)).isNotEmpty();
        assertThat(roleRepository.findByTenantId(tenantId))
                .extracting("code")
                .contains("TENANT_MEMBER", "TENANT_ADMIN");
    }
}
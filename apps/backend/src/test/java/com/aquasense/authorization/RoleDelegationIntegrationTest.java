package com.aquasense.authorization;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.authorization.infrastructure.RoleRepository;
import com.aquasense.authorization.infrastructure.UserRoleEntity;
import com.aquasense.authorization.infrastructure.UserRoleRepository;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoleDelegationIntegrationTest extends PostgresIntegrationTest {

    private static final String MEMBER_SUBJECT = "delegate-member-4001";
    private static final String ADMIN_SUBJECT = "delegate-admin-4002";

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
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    private UUID tenantId;
    private UUID customRoleId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Delegate Tenant", "TEN-D-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var member = userIdentityService.findOrCreate(MEMBER_SUBJECT, "member@example.com", "Member");
        var admin = userIdentityService.findOrCreate(ADMIN_SUBJECT, "admin@example.com", "Admin");
        tenantMembershipService.grantMembership(tenantId, member.getId());
        tenantMembershipService.grantMembership(tenantId, admin.getId());

        var adminRole = roleRepository
                .findByTenantIdAndCode(tenantId, AuthorizationService.ROLE_TENANT_ADMIN)
                .orElseThrow();
        UserRoleEntity adminAssignment = new UserRoleEntity();
        adminAssignment.setTenantId(tenantId);
        adminAssignment.setUserId(admin.getId());
        adminAssignment.setRoleId(adminRole.getId());
        adminAssignment.setAccessScope(com.aquasense.authorization.domain.RoleAccessScope.TENANT);
        userRoleRepository.save(adminAssignment);

        var created = authorizationService.createCustomRole(tenantId, "Custom", "CUSTOM_DELEGATE", "Custom role");
        customRoleId = created.getId();
    }

    @Test
    @WithMockUser(username = MEMBER_SUBJECT)
    void memberCannotGrantPermissionsBeyondOwnScope() throws Exception {
        mockMvc.perform(put("/api/v1/roles/" + customRoleId + "/permissions")
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"permissionCodes":["organization.manage"]}
                                """)
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = ADMIN_SUBJECT)
    void tenantAdminCanGrantPermissionsTheyHold() throws Exception {
        mockMvc.perform(put("/api/v1/roles/" + customRoleId + "/permissions")
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"permissionCodes":["organization.read","organization.manage"]}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = MEMBER_SUBJECT)
    void memberCannotPatchTenantSettings() throws Exception {
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings":{"organization":{"maxHierarchyDepth":5}}}
                                """)
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }
}
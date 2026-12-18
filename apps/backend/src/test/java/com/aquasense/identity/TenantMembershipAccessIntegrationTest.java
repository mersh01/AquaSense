package com.aquasense.identity;

import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantMembershipAccessIntegrationTest extends PostgresIntegrationTest {

    private static final String SUBJECT = "oidc-subject-1001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    private UUID tenantId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Member Tenant", "TEN-M-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var user = userIdentityService.findOrCreate(SUBJECT, "user@example.com", "Test User");
        tenantMembershipService.grantMembership(tenantId, user.getId());
    }

    @Test
    @WithMockUser(username = SUBJECT)
    void membershipGrantsOrganizationAccessWithoutDevTenantAuthority() throws Exception {
        mockMvc.perform(get("/api/v1/organization-levels")
                        .header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = SUBJECT)
    void userWithoutMembershipCannotAccessTenantRoutes() throws Exception {
        UUID otherTenant = tenantManagementService
                .create("Other", "TEN-O-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        mockMvc.perform(get("/api/v1/organization-levels")
                        .header("X-Tenant-ID", otherTenant.toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = SUBJECT, roles = "PLATFORM_OPERATOR")
    void platformOperatorWithMembershipCanAccessTenantOrganizationRoutes() throws Exception {
        mockMvc.perform(get("/api/v1/organization-levels")
                        .header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "platform-only-subject", roles = "PLATFORM_OPERATOR")
    void platformOperatorWithoutMembershipCannotAccessTenantOrganizationRoutes() throws Exception {
        userIdentityService.findOrCreate("platform-only-subject", "platform-only@example.com", "Platform Only");
        mockMvc.perform(get("/api/v1/organization-levels")
                        .header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = SUBJECT)
    void userProfileEndpointReturnsProvisionedUser() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = SUBJECT)
    void memberCanLoadTenantPermissionsWhenTenantHeaderProvided() throws Exception {
        mockMvc.perform(get("/api/v1/users/me/permissions")
                        .header("X-Tenant-ID", tenantId.toString()))
                .andExpect(status().isOk());
    }
}
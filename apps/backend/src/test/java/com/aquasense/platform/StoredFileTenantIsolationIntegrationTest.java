package com.aquasense.platform;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StoredFileTenantIsolationIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    private UUID tenantA;
    private UUID tenantB;

    @BeforeEach
    void setUp() {
        tenantA = tenantManagementService
                .create("File A", "TEN-FA-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        tenantB = tenantManagementService
                .create("File B", "TEN-FB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var user = userIdentityService.findOrCreate("file-iso", "fileiso@example.com", "Iso User");
        tenantMembershipService.grantMembership(tenantA, user.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantB, user.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
    }

    @Test
    void fileMetadataDeniedOnTenantHeaderMismatch() throws Exception {
        UUID randomId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/files/{id}", randomId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB)))
                .andExpect(status().isForbidden());
    }
}
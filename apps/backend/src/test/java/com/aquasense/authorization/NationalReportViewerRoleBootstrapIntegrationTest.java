package com.aquasense.authorization;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class NationalReportViewerRoleBootstrapIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private AuthorizationService authorizationService;

    @Test
    void bootstrapsNationalReportViewerRoleWithExpectedPermissions() {
        UUID tenantId = tenantManagementService
                .create("Nat Role Tenant", "TEN-NRV-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        authorizationService.bootstrapTenantRoles(tenantId);

        var national = authorizationService.listTenantRoles(tenantId).stream()
                .filter(role -> AuthorizationService.ROLE_NATIONAL_REPORT_VIEWER.equals(role.getCode()))
                .findFirst()
                .orElseThrow();
        assertThat(authorizationService.listRolePermissionCodes(tenantId, national.getId()))
                .containsExactlyInAnyOrder("report.national.read", "report.dashboard.read");
    }
}
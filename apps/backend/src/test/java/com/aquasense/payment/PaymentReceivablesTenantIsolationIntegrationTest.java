package com.aquasense.payment;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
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
class PaymentReceivablesTenantIsolationIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Test
    void receivablesAgingRequiresTenantMembership() throws Exception {
        UUID tenantA = tenantManagementService
                .create("Recv A", "TEN-RCVA-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        UUID tenantB = tenantManagementService
                .create("Recv B", "TEN-RCVB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var adminA = userIdentityService.findOrCreate("recv-iso-a", "rcva@example.com", "Admin A");
        tenantMembershipService.grantMembership(tenantA, adminA.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        mockMvc.perform(get("/api/v1/payments/receivables/aging")
                        .queryParam("asOfDate", "2026-12-16")
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB)))
                .andExpect(status().is4xxClientError());
    }
}
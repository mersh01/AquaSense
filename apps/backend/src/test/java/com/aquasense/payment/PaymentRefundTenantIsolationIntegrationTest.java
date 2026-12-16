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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentRefundTenantIsolationIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Test
    void cannotRefundForeignPayment() throws Exception {
        UUID tenantA = tenantManagementService
                .create("Rfd A", "TEN-RFDA-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        UUID tenantB = tenantManagementService
                .create("Rfd B", "TEN-RFDB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var adminA = userIdentityService.findOrCreate("rfd-iso-a", "rfda@example.com", "Admin A");
        tenantMembershipService.grantMembership(tenantA, adminA.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        UUID foreignPaymentId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/payments/{id}/refunds", foreignPaymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 1.00,
                                  "reason": "Cross tenant",
                                  "allocations": []
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/payments/{id}/refunds", foreignPaymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 1.00,
                                  "reason": "Wrong tenant header",
                                  "allocations": []
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().is4xxClientError());
    }
}
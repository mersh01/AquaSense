package com.aquasense.billing;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BillingInvoiceAdjustmentTenantIsolationIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Test
    void cannotAdjustOrListAdjustmentsForForeignInvoice() throws Exception {
        UUID tenantA = tenantManagementService
                .create("Adj A", "TEN-ADA-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        UUID tenantB = tenantManagementService
                .create("Adj B", "TEN-ADB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var adminA = userIdentityService.findOrCreate("adj-iso-a", "ada@example.com", "Admin A");
        tenantMembershipService.grantMembership(tenantA, adminA.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        UUID foreignInvoiceId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/billing/invoices/{id}/adjustments", foreignInvoiceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "adjustmentType": "CREDIT",
                                  "amount": 1.00,
                                  "reason": "Cross tenant"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/billing/invoices/{id}/adjustments", foreignInvoiceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post(
                                "/api/v1/billing/invoices/{invoiceId}/adjustments/{adjustmentId}/approve",
                                foreignInvoiceId,
                                UUID.randomUUID())
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .with(csrf()))
                .andExpect(status().isNotFound());

        mockMvc.perform(post(
                                "/api/v1/billing/invoices/{invoiceId}/adjustments/{adjustmentId}/reject",
                                foreignInvoiceId,
                                UUID.randomUUID())
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Cross tenant"}
                                """)
                        .with(csrf()))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/billing/invoices/{id}/adjustments", foreignInvoiceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "adjustmentType": "CREDIT",
                                  "amount": 1.00,
                                  "reason": "Wrong tenant header"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().is4xxClientError());
    }
}
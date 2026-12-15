package com.aquasense.billing;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BillingInvoiceRebillReferenceTenantIsolationIntegrationTest extends PostgresIntegrationTest {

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

    @Test
    void cannotRebillUsingCancelledInvoiceFromAnotherTenant() throws Exception {
        UUID tenantA = tenantManagementService
                .create("Reb A", "TEN-RA-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        UUID tenantB = tenantManagementService
                .create("Reb B", "TEN-RB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var adminB = userIdentityService.findOrCreate("reb-iso-b", "rb@example.com", "Admin B");
        tenantMembershipService.grantMembership(tenantB, adminB.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        var adminA = userIdentityService.findOrCreate("reb-iso-a", "ra@example.com", "Admin A");
        tenantMembershipService.grantMembership(tenantA, adminA.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult periodB = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantB))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "B Period",
                                  "startDate": "2026-12-01",
                                  "endDate": "2026-12-31"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID periodBId = UUID.fromString(objectMapper
                .readTree(periodB.getResponse().getContentAsString())
                .get("id")
                .asText());

        UUID foreignInvoice = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/billing/invoices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "tariffPlanId": "%s",
                                  "billingPeriodId": "%s",
                                  "serviceConnectionId": "%s",
                                  "replacesInvoiceId": "%s"
                                }
                                """,
                                UUID.randomUUID(), periodBId, UUID.randomUUID(), foreignInvoice))
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }
}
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BillingPeriodTenantIsolationIntegrationTest extends PostgresIntegrationTest {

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
    void tenantCannotAccessAnotherTenantsBillingPeriod() throws Exception {
        UUID tenantA = tenantManagementService
                .create("Bill A", "TEN-BA-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        UUID tenantB = tenantManagementService
                .create("Bill B", "TEN-BB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var adminA = userIdentityService.findOrCreate("bill-a", "billa@example.com", "A");
        var adminB = userIdentityService.findOrCreate("bill-b", "billb@example.com", "B");
        tenantMembershipService.grantMembership(tenantA, adminA.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantB, adminB.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult created = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "Private",
                                  "startDate": "2026-02-01",
                                  "endDate": "2026-02-28"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID periodId =
                UUID.fromString(objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(get("/api/v1/billing-periods/{id}", periodId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantB))
                        .with(TenantTestAuthentication.withTenantHeader(tenantB)))
                .andExpect(status().isNotFound());
    }
}
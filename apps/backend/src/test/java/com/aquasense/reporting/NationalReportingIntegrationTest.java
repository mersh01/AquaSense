package com.aquasense.reporting;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NationalReportingIntegrationTest extends PostgresIntegrationTest {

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

    @Autowired
    private AuthorizationService authorizationService;

    private UUID tenantId;
    private UUID tenantAdminUserId;

    @BeforeEach
    void seedTenantWithCustomer() throws Exception {
        tenantId = tenantManagementService
                .create(
                        "National A",
                        "TEN-NAT-A-" + UUID.randomUUID().toString().substring(0, 6),
                        "UTC",
                        "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("nat-admin", "nat@example.com", "Nat Admin");
        tenantAdminUserId = admin.getId();
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-NAT-1",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "National Customer"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    @Test
    void tenantUserCannotAccessPlatformNationalIndicators() throws Exception {
        mockMvc.perform(get("/api/v1/platform/reports/national-indicators")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantAdminDoesNotReceiveNationalReadByDefault() {
        assertThat(authorizationService.userHasPermission(tenantAdminUserId, tenantId, "report.national.read"))
                .isFalse();
        assertThat(authorizationService.userHasPermission(tenantAdminUserId, tenantId, "report.dashboard.read"))
                .isTrue();
    }

    @Test
    void nationalReportViewerCanAccessTenantNationalIndicators() throws Exception {
        var analyst = userIdentityService.findOrCreate("nat-analyst", "natanalyst@example.com", "Nat Analyst");
        tenantMembershipService.grantMembership(
                tenantId, analyst.getId(), AuthorizationService.ROLE_NATIONAL_REPORT_VIEWER);
        assertThat(authorizationService.userHasPermission(analyst.getId(), tenantId, "report.national.read"))
                .isTrue();

        var response = mockMvc.perform(get("/api/v1/reports/national-indicators")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "nat-analyst"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(response.getResponse().getContentAsString());
        assertThat(body.get("participatingTenantCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(body.get("totals").get("totalCustomers").asLong()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void platformOperatorReceivesAggregatesAcrossParticipatingTenants() throws Exception {
        var response = mockMvc.perform(get("/api/v1/platform/reports/national-indicators").with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(response.getResponse().getContentAsString());
        assertThat(body.get("participatingTenantCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(body.get("totals").get("totalCustomers").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(body.get("tenants").isArray()).isTrue();
        assertThat(body.get("coverageScope").asText()).isEqualTo("NATIONAL_PARTICIPANTS");
        assertThat(body.get("metricDefinitions").isArray()).isTrue();
        assertThat(body.get("currencyNote").asText()).isNotBlank();
    }
}
package com.aquasense.reporting;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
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
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(roles = "PLATFORM_OPERATOR")
class NationalReportingParticipantIntegrationTest extends PostgresIntegrationTest {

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

    private UUID includedTenantId;
    private UUID excludedTenantId;

    @BeforeEach
    void seedTenantsWithCustomers() throws Exception {
        includedTenantId = tenantManagementService
                .create(
                        "Included Utility",
                        "TEN-INC-" + UUID.randomUUID().toString().substring(0, 6),
                        "UTC",
                        "ETB")
                .getId();
        excludedTenantId = tenantManagementService
                .create(
                        "Excluded Utility",
                        "TEN-EXC-" + UUID.randomUUID().toString().substring(0, 6),
                        "UTC",
                        "ETB")
                .getId();

        var admin = userIdentityService.findOrCreate("nat-part-admin", "natpart@example.com", "Nat Part Admin");
        tenantMembershipService.grantMembership(includedTenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(excludedTenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        createCustomer(includedTenantId, "CUS-INC");
        createCustomer(excludedTenantId, "CUS-EXC");

        mockMvc.perform(patch("/api/v1/platform/tenants/{id}/national-reporting", excludedTenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"participant": false}
                                """))
                .andExpect(status().isOk());
    }

    private void createCustomer(UUID tenantId, String customerNumber) throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerNumber": "%s",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Customer %s"
                                }
                                """,
                                customerNumber, customerNumber))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    @Test
    void nationalAggregatesExcludeOptedOutTenants() throws Exception {
        var response = mockMvc.perform(get("/api/v1/platform/reports/national-indicators").with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(response.getResponse().getContentAsString());
        JsonNode tenants = body.get("tenants");
        var ids = StreamSupport.stream(tenants.spliterator(), false)
                .map(node -> node.get("tenantId").asText())
                .toList();
        assertThat(ids).contains(includedTenantId.toString());
        assertThat(ids).doesNotContain(excludedTenantId.toString());
    }
}
package com.aquasense.platform.api;

import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantWorkloadQuotaIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create(
                        "Quota Utility",
                        "TEN-Q-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void platformCanSetQuotasAndReadWorkload() throws Exception {
        mockMvc.perform(patch("/api/v1/platform/tenants/{id}/quotas", tenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "maxCustomers": 1,
                                  "maxServiceConnections": 5,
                                  "maxDevices": 2,
                                  "maxTenantMemberships": 10
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxCustomers").value(1));

        mockMvc.perform(get("/api/v1/platform/tenants/{id}/workload", tenantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usage.customers").value(0))
                .andExpect(jsonPath("$.limits.maxCustomers").value(1));
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void tenantAdminCannotPatchQuotasViaTenantSettings() throws Exception {
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "settings": {
                                    "quotas": { "maxCustomers": 999999 }
                                  }
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void customerCreateRejectedWhenQuotaExceeded() throws Exception {
        mockMvc.perform(patch("/api/v1/platform/tenants/{id}/quotas", tenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "maxCustomers": 1,
                                  "maxServiceConnections": null,
                                  "maxDevices": null,
                                  "maxTenantMemberships": null
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-1",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "First"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-2",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Second"
                                }
                                """))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void workloadSnapshotIncludesNearLimitResourceHealth() throws Exception {
        mockMvc.perform(patch("/api/v1/platform/tenants/{id}/quotas", tenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "maxCustomers": 5,
                                  "maxServiceConnections": null,
                                  "maxDevices": null,
                                  "maxTenantMemberships": null
                                }
                                """))
                .andExpect(status().isOk());

        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(post("/api/v1/customers")
                            .with(TenantTestAuthentication.memberOfTenant(tenantId))
                            .with(TenantTestAuthentication.withTenantHeader(tenantId))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(
                                    """
                                    {
                                      "customerNumber": "CUS-NL-%d",
                                      "customerType": "INDIVIDUAL",
                                      "fullName": "Near limit %d"
                                    }
                                    """
                                            .formatted(i, i)))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/v1/platform/tenants/{id}/workload", tenantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usage.customers").value(4))
                .andExpect(jsonPath("$.resources[0].resource").value("customers"))
                .andExpect(jsonPath("$.resources[0].status").value("NEAR_LIMIT"))
                .andExpect(jsonPath("$.resources[0].utilizationPercent").value(80.0));
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void workloadNearLimitThresholdFollowsTenantGeneralSetting() throws Exception {
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "settings": {
                                    "general": {
                                      "workloadQuotaNearLimitPercent": 90
                                    }
                                  }
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/platform/tenants/{id}/quotas", tenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "maxCustomers": 5,
                                  "maxServiceConnections": null,
                                  "maxDevices": null,
                                  "maxTenantMemberships": null
                                }
                                """))
                .andExpect(status().isOk());

        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(post("/api/v1/customers")
                            .with(TenantTestAuthentication.memberOfTenant(tenantId))
                            .with(TenantTestAuthentication.withTenantHeader(tenantId))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(
                                    """
                                    {
                                      "customerNumber": "CUS-TH-%d",
                                      "customerType": "INDIVIDUAL",
                                      "fullName": "Threshold %d"
                                    }
                                    """
                                            .formatted(i, i)))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(get("/api/v1/platform/tenants/{id}/workload", tenantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resources[0].resource").value("customers"))
                .andExpect(jsonPath("$.resources[0].status").value("OK"))
                .andExpect(jsonPath("$.resources[0].utilizationPercent").value(80.0));
    }
}
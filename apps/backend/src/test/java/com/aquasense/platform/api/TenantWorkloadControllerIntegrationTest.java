package com.aquasense.platform.api;

import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantWorkloadControllerIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    private UUID tenantId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create(
                        "Workload Read Tenant",
                        "TEN-WL-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
    }

    @Test
    void tenantMemberCanReadWorkloadForOwnTenant() throws Exception {
        mockMvc.perform(get("/api/v1/tenant/workload")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value(tenantId.toString()))
                .andExpect(jsonPath("$.usage.customers").value(0))
                .andExpect(jsonPath("$.resources.length()").value(4))
                .andExpect(jsonPath("$.resources[0].resource").value("customers"))
                .andExpect(jsonPath("$.resources[0].status").value("OK"));
    }

    @Test
    void mismatchedTenantHeaderDenied() throws Exception {
        UUID otherTenant = tenantManagementService
                .create("Other", "TEN-OTH-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        mockMvc.perform(get("/api/v1/tenant/workload")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenant)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void platformOperatorWithoutTenantContextDenied() throws Exception {
        mockMvc.perform(get("/api/v1/tenant/workload")).andExpect(status().isBadRequest());
    }
}
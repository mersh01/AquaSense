package com.aquasense.platform.api;

import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import org.junit.jupiter.api.BeforeEach;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantSettingsControllerTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    private UUID tenantId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Settings Tenant", "TEN-SET-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
    }

    @Test
    void returnsApprovedDefaultSettings() throws Exception {
        mockMvc.perform(get("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value(tenantId.toString()))
                .andExpect(jsonPath("$.settings").isMap())
                .andExpect(jsonPath("$.settings.general.billingNotificationsEnabled").value(true))
                .andExpect(jsonPath("$.settings.general.deviceOfflineThresholdHours").value(72))
                .andExpect(jsonPath("$.settings.general.billingVatRatePercent").value(0))
                .andExpect(jsonPath("$.settings.organization.maxHierarchyDepth").value(10));
    }

    @Test
    void patchesSettingsForCurrentTenant() throws Exception {
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "settings": {
                                    "organization": {
                                      "maxHierarchyDepth": 6
                                    }
                                  }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.organization.maxHierarchyDepth").value(6))
                .andExpect(jsonPath("$.settings.general.billingNotificationsEnabled").value(true));
    }

    @Test
    void forbidsCrossTenantSettingsAccess() throws Exception {
        UUID otherTenant = tenantManagementService
                .create("Other", "TEN-OTH-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        mockMvc.perform(get("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenant)))
                .andExpect(status().isForbidden());
    }
}
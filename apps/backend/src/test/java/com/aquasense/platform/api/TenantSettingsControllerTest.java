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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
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

    @Autowired
    private TenantSettingsQueryApi settingsQuery;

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
    void mergesChangesWithoutReturningOrClearingTheCallbackSecret() throws Exception {
        String callbackKey = UUID.randomUUID().toString();
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings":{"general":{"paymentSandboxCallbackSecret":"%s","custom":42}}}
                                """.formatted(callbackKey)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.general.paymentSandboxCallbackSecret").doesNotHaveJsonPath());

        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings":{"general":{"deviceOfflineThresholdHours":48}}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.general.custom").value(42))
                .andExpect(jsonPath("$.settings.general.billingNotificationsEnabled").value(true))
                .andExpect(jsonPath("$.settings.general.paymentSandboxCallbackSecret").doesNotHaveJsonPath());

        mockMvc.perform(get("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.general.deviceOfflineThresholdHours").value(48))
                .andExpect(jsonPath("$.settings.general.paymentSandboxCallbackSecret").doesNotHaveJsonPath());
        assertThat(settingsQuery.resolvePaymentSandboxCallbackSecret(tenantId)).isEqualTo(callbackKey);
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void unlimitedQuotasStayNullInSettings() throws Exception {
        mockMvc.perform(patch("/api/v1/platform/tenants/{id}/quotas", tenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maxCustomers":null,"maxDevices":5}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.settings.quotas.maxCustomers").value(nullValue()))
                .andExpect(jsonPath("$.settings.quotas.maxDevices").value(5));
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
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenant))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings":{"general":{"deviceOfflineThresholdHours":36}}}
                                """))
                .andExpect(status().isForbidden());
    }
}
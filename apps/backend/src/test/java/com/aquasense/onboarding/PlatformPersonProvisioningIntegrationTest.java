package com.aquasense.onboarding;

import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlatformPersonProvisioningIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void createsTenantAdministratorAndListsMembersWithoutKeycloakSubject() throws Exception {
        UUID tenantId = tenantManagementService
                .create("Admin Tenant", "TEN-A-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        String phone = "+25191100" + String.format("%04d", Math.abs(UUID.randomUUID().hashCode() % 10000));

        mockMvc.perform(post("/api/v1/platform/tenants/{tenantId}/administrators", tenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phone": "%s",
                                  "email": "admin-%s@example.com",
                                  "fullName": "Utility Admin",
                                  "password": "ChangeMe1"
                                }
                                """.formatted(phone, UUID.randomUUID().toString().substring(0, 8))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phoneE164").value(phone))
                .andExpect(jsonPath("$.created").value(true));

        mockMvc.perform(get("/api/v1/platform/tenants/{tenantId}/memberships", tenantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fullName").value("Utility Admin"));
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void createsPlatformOperatorAccount() throws Exception {
        String phone = "+25192200" + String.format("%04d", Math.abs(UUID.randomUUID().hashCode() % 10000));
        mockMvc.perform(post("/api/v1/platform/operators")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phone": "%s",
                                  "email": "operator-%s@example.com",
                                  "fullName": "Platform Operator",
                                  "password": "ChangeMe1"
                                }
                                """.formatted(phone, UUID.randomUUID().toString().substring(0, 8))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created").value(true));
    }

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void rejectsDuplicateAdministratorEmail() throws Exception {
        UUID tenantId = tenantManagementService
                .create("Dup Email Tenant", "TEN-D-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        String email = "dup-admin-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        String firstPhone = "+25191100" + String.format("%04d", Math.abs(UUID.randomUUID().hashCode() % 10000));
        String secondPhone = "+25192200" + String.format("%04d", Math.abs(UUID.randomUUID().hashCode() % 10000));

        mockMvc.perform(post("/api/v1/platform/tenants/{tenantId}/administrators", tenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phone": "%s",
                                  "email": "%s",
                                  "fullName": "Utility Admin",
                                  "password": "ChangeMe1"
                                }
                                """.formatted(firstPhone, email)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/platform/tenants/{tenantId}/administrators", tenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phone": "%s",
                                  "email": "%s",
                                  "fullName": "Second Admin",
                                  "password": "ChangeMe1"
                                }
                                """.formatted(secondPhone, email.toUpperCase())))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "TENANT_MEMBER")
    void rejectsNonOperators() throws Exception {
        mockMvc.perform(post("/api/v1/platform/operators")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phone": "+251933000001",
                                  "email": "blocked@example.com",
                                  "fullName": "Blocked",
                                  "password": "ChangeMe1"
                                }
                                """))
                .andExpect(status().isForbidden());
    }
}

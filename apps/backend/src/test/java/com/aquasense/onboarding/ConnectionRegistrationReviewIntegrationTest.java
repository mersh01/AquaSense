package com.aquasense.onboarding;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.onboarding.support.TestSmsSender;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.platform.application.TenantSettingsInitializationService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.aquasense.shared.tenant.TenantContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConnectionRegistrationReviewIntegrationTest extends PostgresIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private TenantManagementService tenants;
    @Autowired private TenantSettingsInitializationService tenantSettingsInitializationService;
    @Autowired private UserIdentityService users;
    @Autowired private TenantMembershipService memberships;
    @Autowired private JdbcTemplate jdbc;

    private UUID tenantId;
    private UUID otherTenantId;

    @BeforeEach
    void setUp() {
        tenantId = tenants
                .create("Review Utility", "REV-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        tenantSettingsInitializationService.initializeForTenant(tenantId);
        jdbc.queryForObject("SELECT set_config('app.tenant_id', ?, false)", String.class, tenantId.toString());
        jdbc.update(
                """
                        UPDATE tenant_settings
                        SET setting_value = setting_value || '{"customerSelfRegistrationEnabled": true}'::jsonb
                        WHERE tenant_id = ? AND setting_key = 'general'
                        """,
                tenantId);
        jdbc.queryForObject("SELECT set_config('app.tenant_id', '', false)", String.class);
        TenantContext.clear();
        UUID adminId = users.findOrCreate("review-admin", "review-admin@example.com", "Review Admin").getId();
        memberships.grantMembership(tenantId, adminId, AuthorizationService.ROLE_TENANT_ADMIN);

        otherTenantId = tenants
                .create("Other Utility", "OTH-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        tenantSettingsInitializationService.initializeForTenant(otherTenantId);
        UUID otherAdmin = users.findOrCreate("other-admin", "other-admin@example.com", "Other Admin").getId();
        memberships.grantMembership(otherTenantId, otherAdmin, AuthorizationService.ROLE_TENANT_ADMIN);
    }

    @Test
    void approveLinksApplicantAndRejectClosesPendingApplication() throws Exception {
        String continuation = registerAndComplete("+251911000201");
        mockMvc.perform(post("/api/v1/public/onboarding/customer/connection-application")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "registrationContinuation", continuation,
                                "tenantId", tenantId,
                                "serviceAddress", "Bole 12",
                                "notes", "New household"))))
                .andExpect(status().isNoContent());

        String listJson = mockMvc.perform(get("/api/v1/connection-registration-applications")
                        .param("status", "PENDING")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "review-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID applicationId = UUID.fromString(mapper.readTree(listJson).get(0).get("id").asText());

        mockMvc.perform(get("/api/v1/connection-registration-applications")
                        .with(TenantTestAuthentication.memberOfTenantAs(otherTenantId, "other-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        String customerJson = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "review-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "customerNumber", "C-201",
                                "customerType", "INDIVIDUAL",
                                "fullName", "Applicant",
                                "phone", "+251911000201",
                                "address", "Bole 12"))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID customerId = UUID.fromString(mapper.readTree(customerJson).get("id").asText());

        mockMvc.perform(post("/api/v1/connection-registration-applications/{id}/approve", applicationId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "review-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("customerId", customerId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        UUID applicantId = jdbc.queryForObject(
                "SELECT user_id FROM connection_registration_applications WHERE id = ?", UUID.class, applicationId);
        Integer links = jdbc.queryForObject(
                """
                        SELECT COUNT(*) FROM customer_user_links
                        WHERE tenant_id = ? AND customer_id = ? AND user_id = ? AND status = 'ACTIVE'
                        """,
                Integer.class,
                tenantId,
                customerId,
                applicantId);
        assertThat(links).isEqualTo(1);

        String continuation2 = registerAndComplete("+251911000202");
        mockMvc.perform(post("/api/v1/public/onboarding/customer/connection-application")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "registrationContinuation", continuation2,
                                "tenantId", tenantId,
                                "serviceAddress", "Kazanchis"))))
                .andExpect(status().isNoContent());
        String pendingJson = mockMvc.perform(get("/api/v1/connection-registration-applications")
                        .param("status", "PENDING")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "review-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID rejectId = UUID.fromString(mapper.readTree(pendingJson).get(0).get("id").asText());
        mockMvc.perform(post("/api/v1/connection-registration-applications/{id}/reject", rejectId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "review-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    private String registerAndComplete(String phone) throws Exception {
        String startResponse = mockMvc.perform(post("/api/v1/public/onboarding/customer/register/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("tenantId", tenantId, "phone", phone))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID challengeId = UUID.fromString(mapper.readTree(startResponse).get("challengeId").asText());
        String continuation = mockMvc.perform(post("/api/v1/public/onboarding/customer/register/verify-phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "challengeId", challengeId, "phone", phone, "code", TestSmsSender.lastCode()))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = mapper.readTree(continuation).get("continuation").asText();
        mockMvc.perform(post("/api/v1/public/onboarding/customer/register/complete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "continuation", token, "password", "Str0ngPass!", "fullName", "Applicant"))))
                .andExpect(status().isNoContent());
        return token;
    }
}

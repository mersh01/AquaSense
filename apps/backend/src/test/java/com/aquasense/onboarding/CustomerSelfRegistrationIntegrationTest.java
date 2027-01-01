package com.aquasense.onboarding;

import com.aquasense.identity.api.OnboardingIdentityApi;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.platform.application.TenantSettingsInitializationService;
import com.aquasense.onboarding.support.TestSmsSender;
import com.aquasense.support.PostgresIntegrationTest;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerSelfRegistrationIntegrationTest extends PostgresIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private TenantManagementService tenants;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TenantSettingsInitializationService tenantSettingsInitializationService;
    @Autowired private OnboardingIdentityApi identity;

  private UUID tenantId;

  @BeforeEach
  void setUp() {
        tenantId = tenants
                .create("Onboard Utility", "ONB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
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
    }

    @Test
    void registrationHappyPathAndEnumerationSafeReset() throws Exception {
        mockMvc.perform(get("/api/v1/public/onboarding/utilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.tenantId == '" + tenantId + "')]").isNotEmpty());

        String startBody = mapper.writeValueAsString(Map.of("tenantId", tenantId, "phone", "+251911000001"));
        String startResponse = mockMvc.perform(post("/api/v1/public/onboarding/customer/register/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startBody))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        UUID challengeId = UUID.fromString(mapper.readTree(startResponse).get("challengeId").asText());
        String code = TestSmsSender.lastCode();
        assertThat(code).isNotBlank();

        String verifyBody =
                mapper.writeValueAsString(Map.of("challengeId", challengeId, "phone", "+251911000001", "code", code));
        String continuation = mockMvc.perform(post("/api/v1/public/onboarding/customer/register/verify-phone")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyBody))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = mapper.readTree(continuation).get("continuation").asText();

        mockMvc.perform(post("/api/v1/public/onboarding/customer/register/complete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of(
                                "continuation", token,
                                "password", "Str0ngPass!",
                                "fullName", "Self Register"))))
                .andExpect(status().isNoContent());

        assertThat(identity.findUserIdByPhoneE164("+251911000001")).isPresent();

        mockMvc.perform(post("/api/v1/public/onboarding/password-reset/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("phone", "+251999999999"))))
                .andExpect(status().isOk());
    }

}
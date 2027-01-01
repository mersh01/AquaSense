package com.aquasense.translation;

import com.aquasense.alert.application.AlertManagementService;
import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.onboarding.support.TestSmsSender;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BackendMessageIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Autowired
    private AlertManagementService alertManagementService;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID tenantId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Message Tenant", "TEN-MSG-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("msg-admin", "msg-admin@example.com", "Message Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        jdbc.update(
                """
                        UPDATE tenant_settings
                        SET setting_value = setting_value || '{"customerSelfRegistrationEnabled": true}'::jsonb
                        WHERE tenant_id = ? AND setting_key = 'general'
                        """,
                tenantId);
    }

    @Test
    void errorResponsesKeepDetailAndAddStableCode() throws Exception {
        mockMvc.perform(patch("/api/v1/users/me")
                        .with(user("msg-admin"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferredLanguage\":\"zz\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Unsupported language: zz"))
                .andExpect(jsonPath("$.message").value("Unsupported language: zz"))
                .andExpect(jsonPath("$.code").value("DOMAIN_ERROR"))
                .andExpect(jsonPath("$.parameters").isMap());
    }

    @Test
    void otpSmsUsesAcceptLanguage() throws Exception {
        mockMvc.perform(post("/api/v1/public/onboarding/customer/register/start")
                        .header("Accept-Language", "am")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("tenantId", tenantId, "phone", "+251911000111"))))
                .andExpect(status().isOk());

        assertThat(TestSmsSender.lastCode()).isNotBlank();
        assertThat(TestSmsSender.lastMessage()).contains(TestSmsSender.lastCode());
        assertThat(TestSmsSender.lastMessage()).contains("ኮድዎ");
        assertThat(TestSmsSender.lastMessage()).doesNotContain("Your AquaSense code is");
    }

    @Test
    void systemAlertTitleFollowsRequestLanguage() throws Exception {
        TenantContext.setTenantId(tenantId);
        jdbc.queryForObject("SELECT set_config('app.tenant_id', ?, false)", String.class, tenantId.toString());
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        "msg-admin",
                        "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        try {
            alertManagementService.raiseOrDeduplicate(
                    null,
                    "HIGH_CONSUMPTION",
                    "HIGH",
                    "msg-alert-" + UUID.randomUUID(),
                    "High water consumption detected",
                    "Interval consumption 12 m3",
                    "DEVICE",
                    UUID.randomUUID(),
                    "alerts.highConsumptionTitle",
                    "alerts.highConsumptionDescription",
                    Map.of(
                            "consumption", "12",
                            "unit", "m3",
                            "periodStart", "start",
                            "periodEnd", "end",
                            "threshold", "10",
                            "startRegister", "1",
                            "endRegister", "13"));
        } finally {
            jdbc.queryForObject("SELECT set_config('app.tenant_id', '', false)", String.class);
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }

        mockMvc.perform(get("/api/v1/alerts")
                        .header("Accept-Language", "am")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, "msg-admin"))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("ከፍተኛ የውሃ ፍጆታ ተገኝቷል"));
    }
}

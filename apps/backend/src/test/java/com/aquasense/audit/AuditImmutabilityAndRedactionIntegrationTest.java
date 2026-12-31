package com.aquasense.audit;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.audit.application.AuditSecretRedactor;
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
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditImmutabilityAndRedactionIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private AuditRecordingApi auditRecordingApi;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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

    private UUID tenantId;
    private UUID otherTenantId;
    private UUID actorUserId;

    @BeforeEach
    void setUp() {
        tenantId = tenantManagementService
                .create("Audit Tenant", "TEN-AUD-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        otherTenantId = tenantManagementService
                .create("Other Audit Tenant", "TEN-AUDB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var actor = userIdentityService.findOrCreate("aud-admin", "aud@example.com", "Audit Admin");
        actorUserId = actor.getId();
        tenantMembershipService.grantMembership(tenantId, actorUserId, AuthorizationService.ROLE_TENANT_ADMIN);
    }

    @Test
    void redactsSecretsBlocksUpdateAndDeleteAndIsolatesByTenant() throws Exception {
        UUID resourceId = UUID.randomUUID();
        auditRecordingApi.recordTenantAction(
                tenantId,
                actorUserId,
                "SETTINGS_UPDATED",
                "TENANT_SETTINGS",
                resourceId,
                Map.of("paymentSandboxCallbackSecret", "old-secret-12345678", "status", "ACTIVE"),
                Map.of(
                        "paymentSandboxCallbackSecret", "new-secret-87654321",
                        "apiKey", "live-key-xyz",
                        "credentials", Map.of("secret", "abc"),
                        "metadata", Map.of("token", "jwt-abc", "label", "primary"),
                        "name", "Main Utility"));

        MvcResult result = mockMvc.perform(get("/api/v1/audit-logs")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString()).get("content");
        assertThat(content).isNotEmpty();
        JsonNode entry = content.get(0);
        UUID auditId = UUID.fromString(entry.get("id").asText());
        assertThat(entry.get("oldValues").get("paymentSandboxCallbackSecret").asText())
                .isEqualTo(AuditSecretRedactor.REDACTED);
        assertThat(entry.get("oldValues").get("status").asText()).isEqualTo("ACTIVE");
        assertThat(entry.get("newValues").get("paymentSandboxCallbackSecret").asText())
                .isEqualTo(AuditSecretRedactor.REDACTED);
        assertThat(entry.get("newValues").get("apiKey").asText()).isEqualTo(AuditSecretRedactor.REDACTED);
        assertThat(entry.get("newValues").get("credentials").asText()).isEqualTo(AuditSecretRedactor.REDACTED);
        assertThat(entry.get("newValues").get("metadata").get("token").asText())
                .isEqualTo(AuditSecretRedactor.REDACTED);
        assertThat(entry.get("newValues").get("metadata").get("label").asText()).isEqualTo("primary");
        assertThat(entry.get("newValues").get("name").asText()).isEqualTo("Main Utility");
        assertThat(entry.get("resourceLabel").asText()).isEqualTo("Main Utility");

        // Database trigger blocks UPDATE and DELETE on audit_logs (FR-AUD-002)
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "UPDATE audit_logs SET action = 'TAMPERED' WHERE id = ?", auditId))
                .isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM audit_logs WHERE id = ?", auditId))
                .isInstanceOf(DataAccessException.class);

        // Cross-tenant query returns empty for otherTenantId
        MvcResult otherResult = mockMvc.perform(get("/api/v1/audit-logs")
                        .with(TenantTestAuthentication.memberOfTenant(otherTenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(otherResult.getResponse().getContentAsString()).get("content"))
                .isEmpty();

        // Cross-tenant header mismatch denied
        mockMvc.perform(get("/api/v1/audit-logs")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isForbidden());

        // Search filter & CSV export (FR-AUD-004)
        MvcResult filtered = mockMvc.perform(get("/api/v1/audit-logs")
                        .param("action", "SETTINGS_UPDATED")
                        .param("resourceType", "TENANT_SETTINGS")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(filtered.getResponse().getContentAsString()).get("content"))
                .hasSize(1);

        MvcResult csvRes = mockMvc.perform(get("/api/v1/audit-logs/export")
                        .param("action", "SETTINGS_UPDATED")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        String csvBody = csvRes.getResponse().getContentAsString();
        assertThat(csvBody).contains("id,tenantId,actorUserId,action,resourceType,resourceId,createdAt,resourceLabel");
        assertThat(csvBody).contains("SETTINGS_UPDATED,TENANT_SETTINGS");
        assertThat(csvBody).contains("Main Utility");

        MvcResult options = mockMvc.perform(get("/api/v1/audit-logs/filter-options")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode filterOptions = objectMapper.readTree(options.getResponse().getContentAsString());
        assertThat(filterOptions.get("actions").toString()).contains("SETTINGS_UPDATED");
        assertThat(filterOptions.get("resourceTypes").toString()).contains("TENANT_SETTINGS");

        MvcResult otherOptions = mockMvc.perform(get("/api/v1/audit-logs/filter-options")
                        .with(TenantTestAuthentication.memberOfTenant(otherTenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode otherFilters = objectMapper.readTree(otherOptions.getResponse().getContentAsString());
        assertThat(otherFilters.get("actions")).isEmpty();
        assertThat(otherFilters.get("resourceTypes")).isEmpty();
    }
}

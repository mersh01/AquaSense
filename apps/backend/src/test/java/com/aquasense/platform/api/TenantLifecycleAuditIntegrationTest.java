package com.aquasense.platform.api;

import com.aquasense.audit.infrastructure.AuditLogRepository;
import com.aquasense.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantLifecycleAuditIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @WithMockUser(username = "platform", roles = "PLATFORM_OPERATOR")
    void suspendAndActivateTenantWritesAuditLogs() throws Exception {
        String code = "AUDIT-" + UUID.randomUUID().toString().substring(0, 8);
        String body = mockMvc.perform(post("/api/v1/platform/tenants")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Audit Utility",
                                  "code": "%s",
                                  "timezone": "UTC",
                                  "currencyCode": "ETB"
                                }
                                """.formatted(code)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode created = objectMapper.readTree(body);
        UUID tenantId = UUID.fromString(created.get("id").asText());

        mockMvc.perform(post("/api/v1/platform/tenants/{id}/suspend", tenantId).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/platform/tenants/{id}/activate", tenantId).with(csrf()))
                .andExpect(status().isOk());

        var logs = auditLogRepository.findByResourceTypeAndResourceIdOrderByCreatedAtDesc("TENANT", tenantId);
        assertThat(logs).hasSize(2);
        assertThat(logs.get(0).getAction()).isEqualTo("TENANT_ACTIVATED");
        assertThat(logs.get(1).getAction()).isEqualTo("TENANT_SUSPENDED");
    }
}
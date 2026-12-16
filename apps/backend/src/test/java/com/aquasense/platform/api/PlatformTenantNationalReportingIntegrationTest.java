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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlatformTenantNationalReportingIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @WithMockUser(roles = "PLATFORM_OPERATOR")
    void updatesNationalReportingParticipationAndAudits() throws Exception {
        String code = "NAT-PART-" + UUID.randomUUID().toString().substring(0, 8);
        String body = mockMvc.perform(post("/api/v1/platform/tenants")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Participation Utility",
                                  "code": "%s",
                                  "timezone": "UTC",
                                  "currencyCode": "ETB"
                                }
                                """.formatted(code)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nationalReportingParticipant").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();

        UUID tenantId = UUID.fromString(objectMapper.readTree(body).get("id").asText());

        mockMvc.perform(patch("/api/v1/platform/tenants/{id}/national-reporting", tenantId)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"participant": false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nationalReportingParticipant").value(false));

        var logs = auditLogRepository.findByResourceTypeAndResourceIdOrderByCreatedAtDesc("TENANT", tenantId);
        assertThat(logs).isNotEmpty();
        assertThat(logs.get(0).getAction()).isEqualTo("TENANT_NATIONAL_REPORTING_PARTICIPATION_UPDATED");

    }
}
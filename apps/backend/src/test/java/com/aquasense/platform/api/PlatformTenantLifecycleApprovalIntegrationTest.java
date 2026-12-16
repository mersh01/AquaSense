package com.aquasense.platform.api;

import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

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
@TestPropertySource(properties = "aquasense.platform.tenant-lifecycle.requires-approval=true")
class PlatformTenantLifecycleApprovalIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @WithMockUser(username = "platform-requester", roles = "PLATFORM_OPERATOR")
    void suspendRequiresSecondOperatorApproval() throws Exception {
        UUID tenantId = tenantManagementService
                .create("LC", "TEN-LC-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        mockMvc.perform(post("/api/v1/platform/tenants/{id}/suspend", tenantId).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/platform/tenant-lifecycle-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("SUSPEND"))
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        UUID requestId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(get("/api/v1/platform/tenant-lifecycle-requests"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get(0)
                .get("id")
                .asText());

        mockMvc.perform(post("/api/v1/platform/tenant-lifecycle-requests/{id}/approve", requestId)
                        .with(csrf()))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post("/api/v1/platform/tenant-lifecycle-requests/{id}/approve", requestId)
                        .with(csrf())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("platform-approver")
                                .roles("PLATFORM_OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenant.status").value("SUSPENDED"))
                .andExpect(jsonPath("$.request.status").value("APPROVED"));

        assertThat(tenantManagementService.get(tenantId).getStatus().name()).isEqualTo("SUSPENDED");
    }

    @Test
    @WithMockUser(username = "platform-a", roles = "PLATFORM_OPERATOR")
    void canRejectPendingLifecycleRequest() throws Exception {
        JsonNode created = objectMapper.readTree(mockMvc.perform(post("/api/v1/platform/tenants")
                        .with(csrf())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Reject Utility",
                                  "code": "TEN-REJ-%s",
                                  "timezone": "UTC",
                                  "currencyCode": "ETB"
                                }
                                """
                                .formatted(UUID.randomUUID().toString().substring(0, 8))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID tenantId = UUID.fromString(created.get("id").asText());
        mockMvc.perform(post("/api/v1/platform/tenants/{id}/suspend", tenantId).with(csrf()))
                .andExpect(status().isOk());

        UUID requestId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(get("/api/v1/platform/tenant-lifecycle-requests"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get(0)
                .get("id")
                .asText());

        mockMvc.perform(post("/api/v1/platform/tenant-lifecycle-requests/{id}/reject", requestId)
                        .with(csrf())
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                .user("platform-b")
                                .roles("PLATFORM_OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        assertThat(tenantManagementService.get(tenantId).getStatus().name()).isEqualTo("ACTIVE");
    }
}
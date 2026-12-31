package com.aquasense.alert;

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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AlertIntegrationTest extends PostgresIntegrationTest {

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
    private UUID orgUnitId;
    private UUID operatorUserId;
    private UUID outsiderUserId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Alert Tenant", "TEN-ALT-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        otherTenantId = tenantManagementService
                .create("Other Alert Tenant", "TEN-ALTB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var operator = userIdentityService.findOrCreate("alt-operator", "alt@example.com", "Alert Operator");
        operatorUserId = operator.getId();
        tenantMembershipService.grantMembership(tenantId, operatorUserId, AuthorizationService.ROLE_TENANT_ADMIN);

        var outsider = userIdentityService.findOrCreate("alt-outsider", "outsider@example.com", "Outsider");
        outsiderUserId = outsider.getId();
        tenantMembershipService.grantMembership(
                otherTenantId, outsiderUserId, AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Zone","code":"ZONE","depth":1,"allowedParentLevelIds":[]}
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID levelId = UUID.fromString(
                objectMapper.readTree(level.getResponse().getContentAsString()).get("id").asText());

        MvcResult unit = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"name":"Central","code":"CTR","levelId":"%s","status":"ACTIVE"}
                                """,
                                levelId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    void deduplicatesActiveAlertsTracksLifecycleAndEnforcesTenantIsolation() throws Exception {
        String payload = String.format(
                """
                {
                  "organizationUnitId": "%s",
                  "alertType": "POTENTIAL_LEAK",
                  "severity": "MEDIUM",
                  "dedupeKey": "leak:sc-100",
                  "title": "Continuous night flow detected",
                  "description": "Flow exceeded 200 L/h between 01:00 and 04:00"
                }
                """,
                orgUnitId);

        MvcResult created = mockMvc.perform(post("/api/v1/alerts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode createdJson = objectMapper.readTree(created.getResponse().getContentAsString());
        UUID alertId = UUID.fromString(createdJson.get("id").asText());
        assertThat(createdJson.get("status").asText()).isEqualTo("OPEN");
        assertThat(createdJson.get("occurrenceCount").asInt()).isEqualTo(1);

        // Repeated event with same dedupeKey returns 200 and increments occurrenceCount
        MvcResult deduped = mockMvc.perform(post("/api/v1/alerts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode dedupedJson = objectMapper.readTree(deduped.getResponse().getContentAsString());
        assertThat(dedupedJson.get("id").asText()).isEqualTo(alertId.toString());
        assertThat(dedupedJson.get("occurrenceCount").asInt()).isEqualTo(2);

        // Assigning outsider without membership in tenant is rejected
        mockMvc.perform(post("/api/v1/alerts/{id}/assign", alertId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"assignedToUserId\":\"%s\"}", outsiderUserId))
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        // Assign to tenant operator
        mockMvc.perform(post("/api/v1/alerts/{id}/assign", alertId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"assignedToUserId\":\"%s\"}", operatorUserId))
                        .with(csrf()))
                .andExpect(status().isOk());

        // Acknowledge does not mark resolved (FR-ALT-002)
        MvcResult acked = mockMvc.perform(post("/api/v1/alerts/{id}/acknowledge", alertId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Dispatching technician\"}")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode ackedJson = objectMapper.readTree(acked.getResponse().getContentAsString());
        assertThat(ackedJson.get("status").asText()).isEqualTo("ACKNOWLEDGED");
        assertThat(ackedJson.get("resolvedAt").isNull()).isTrue();

        // Escalate bumps severity MEDIUM -> HIGH
        MvcResult escalated = mockMvc.perform(post("/api/v1/alerts/{id}/escalate", alertId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"No response within 2h\"}")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode escalatedJson = objectMapper.readTree(escalated.getResponse().getContentAsString());
        assertThat(escalatedJson.get("status").asText()).isEqualTo("ESCALATED");
        assertThat(escalatedJson.get("severity").asText()).isEqualTo("HIGH");

        // Resolve
        MvcResult resolved = mockMvc.perform(post("/api/v1/alerts/{id}/resolve", alertId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resolutionNotes\":\"Pipe coupling replaced\"}")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(resolved.getResponse().getContentAsString()).get("status").asText())
                .isEqualTo("RESOLVED");

        // History contains all 6 transitions
        MvcResult historyResult = mockMvc.perform(get("/api/v1/alerts/{id}/history", alertId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode history = objectMapper.readTree(historyResult.getResponse().getContentAsString());
        assertThat(history).hasSize(6);

        // Raising same dedupeKey after RESOLVED creates a new OPEN alert
        MvcResult reopened = mockMvc.perform(post("/api/v1/alerts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode reopenedJson = objectMapper.readTree(reopened.getResponse().getContentAsString());
        assertThat(reopenedJson.get("id").asText()).isNotEqualTo(alertId.toString());
        assertThat(reopenedJson.get("occurrenceCount").asInt()).isEqualTo(1);

        // Cross-tenant access denied
        mockMvc.perform(get("/api/v1/alerts/{id}", alertId)
                        .with(TenantTestAuthentication.memberOfTenant(otherTenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsUnknownDeviceWhenRaisingAlert() throws Exception {
        mockMvc.perform(post("/api/v1/alerts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceId": "%s",
                                  "alertType": "DEVICE_OFFLINE",
                                  "severity": "HIGH",
                                  "title": "Meter silent"
                                }
                                """.formatted(UUID.randomUUID()))
                        .with(csrf()))
                .andExpect(status().isBadRequest());
    }
}

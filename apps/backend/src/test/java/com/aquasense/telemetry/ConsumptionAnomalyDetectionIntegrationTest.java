package com.aquasense.telemetry;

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

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConsumptionAnomalyDetectionIntegrationTest extends PostgresIntegrationTest {

    private static final UUID SEED_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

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
    private UUID deviceId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Anomaly Tenant", "TEN-ANM-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        otherTenantId = tenantManagementService
                .create("Other Anomaly Tenant", "TEN-ANMB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var admin = userIdentityService.findOrCreate("anm-admin", "anm@example.com", "Anomaly Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        String externalDeviceId = "DEV-ANM-" + UUID.randomUUID().toString().substring(0, 6);
        MvcResult devRes = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceModelId":"%s","serialNumber":"SN-ANM-1","externalDeviceId":"%s"}
                                """,
                                SEED_MODEL_ID, externalDeviceId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        deviceId = UUID.fromString(
                objectMapper.readTree(devRes.getResponse().getContentAsString()).get("id").asText());

        // 10h interval with 25 m3 consumption => 2.5 m3/h
        ingest(externalDeviceId, "anm-1", 10.0, Instant.parse("2026-06-01T00:00:00Z"));
        ingest(externalDeviceId, "anm-2", 35.0, Instant.parse("2026-06-01T10:00:00Z"));
    }

    @Test
    void detectsHighConsumptionAndPotentialLeakUsingConfiguredThresholdsAndDeduplicates() throws Exception {
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"settings":{"general":{"highConsumptionThresholdM3":20.0,"leakMinFlowM3PerHour":1.0}}}
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult eval1 = mockMvc.perform(post("/api/v1/telemetry/anomaly-check")
                        .param("deviceId", deviceId.toString())
                        .param("measuredFrom", "2026-06-01T00:00:00Z")
                        .param("measuredTo", "2026-06-01T23:59:59Z")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json1 = objectMapper.readTree(eval1.getResponse().getContentAsString());
        assertThat(json1.get("alertsTriggered").asInt()).isEqualTo(2);
        assertThat(json1.get("alerts").get(0).get("deduplicated").asBoolean()).isFalse();

        // Re-running deduplicates both active alerts instead of creating duplicates
        MvcResult eval2 = mockMvc.perform(post("/api/v1/telemetry/anomaly-check")
                        .param("deviceId", deviceId.toString())
                        .param("measuredFrom", "2026-06-01T00:00:00Z")
                        .param("measuredTo", "2026-06-01T23:59:59Z")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json2 = objectMapper.readTree(eval2.getResponse().getContentAsString());
        assertThat(json2.get("alertsTriggered").asInt()).isEqualTo(2);
        assertThat(json2.get("alerts").get(0).get("deduplicated").asBoolean()).isTrue();
        assertThat(json2.get("alerts").get(0).get("occurrenceCount").asInt()).isEqualTo(2);

        // Alerts list shows exactly 2 alerts
        MvcResult list = mockMvc.perform(get("/api/v1/alerts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(list.getResponse().getContentAsString()).get("totalElements").asLong())
                .isEqualTo(2L);

        // Cross-tenant denied
        mockMvc.perform(post("/api/v1/telemetry/anomaly-check")
                        .param("deviceId", deviceId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(otherTenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId))
                        .with(csrf()))
                .andExpect(status().isNotFound());
    }

    private void ingest(String externalDeviceId, String messageId, double readingValue, Instant measuredAt)
            throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "%s",
                                  "measuredAt": "%s",
                                  "readingValue": %s,
                                  "readingUnit": "m3"
                                }
                                """,
                                externalDeviceId, messageId, measuredAt, readingValue))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }
}

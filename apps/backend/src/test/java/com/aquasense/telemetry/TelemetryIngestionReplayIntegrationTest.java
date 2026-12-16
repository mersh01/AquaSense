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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TelemetryIngestionReplayIntegrationTest extends PostgresIntegrationTest {

    static final UUID SEED_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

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
    private String externalDeviceId;
    private String adminPrincipal;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Replay Tenant", "TEN-RPL-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("replay-admin", "replay@example.com", "Replay Admin");
        adminPrincipal = "replay-admin";
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        externalDeviceId = "mqtt/replay/dev-1";
        mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-RPL-1",
                                  "externalDeviceId": "%s"
                                }
                                """,
                                SEED_MODEL_ID, externalDeviceId))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    @Test
    void quarantinedFailureCanBeReplayedAfterCorrection() throws Exception {
        String measuredAt = Instant.parse("2026-02-01T10:00:00Z").toString();
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "msg-bad",
                                  "readingValue": -5,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s"
                                }
                                """,
                                externalDeviceId, measuredAt))
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        MvcResult failures = mockMvc.perform(get("/api/v1/telemetry/ingestion-failures")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode row = objectMapper
                .readTree(failures.getResponse().getContentAsString())
                .get("content")
                .get(0);
        UUID failureId = UUID.fromString(row.get("id").asText());
        assertThat(row.get("replayStatus").asText()).isEqualTo("QUARANTINED");
        assertThat(row.get("quarantinePayload")).isNotNull();

        MvcResult replay = mockMvc.perform(post("/api/v1/telemetry/ingestion-failures/{id}/replay", failureId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "msg-bad-replay",
                                  "readingValue": 12.5,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s"
                                }
                                """,
                                externalDeviceId, measuredAt))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(replay.getResponse().getContentAsString()).get("readingId"))
                .isNotNull();

        MvcResult after = mockMvc.perform(get("/api/v1/telemetry/ingestion-failures")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(after.getResponse().getContentAsString())
                        .get("content")
                        .get(0)
                        .get("replayStatus")
                        .asText())
                .isEqualTo("REPLAYED");

        mockMvc.perform(post("/api/v1/telemetry/ingestion-failures/{id}/replay", failureId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "msg-bad-replay-2",
                                  "readingValue": 13,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s"
                                }
                                """,
                                externalDeviceId, measuredAt))
                        .with(csrf()))
                .andExpect(status().isConflict());
    }

    @Test
    void quarantinedFailureCanBeDiscarded() throws Exception {
        String measuredAt = Instant.parse("2026-02-02T10:00:00Z").toString();
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "msg-discard",
                                  "readingValue": -1,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s"
                                }
                                """,
                                externalDeviceId, measuredAt))
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        MvcResult failures = mockMvc.perform(get("/api/v1/telemetry/ingestion-failures")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID failureId = UUID.fromString(objectMapper
                .readTree(failures.getResponse().getContentAsString())
                .get("content")
                .get(0)
                .get("id")
                .asText());

        mockMvc.perform(post("/api/v1/telemetry/ingestion-failures/{id}/discard", failureId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, adminPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isNoContent());
    }
}
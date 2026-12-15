package com.aquasense.telemetry;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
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
class TelemetryValidationIntegrationTest extends PostgresIntegrationTest {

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
    private UUID deviceId;
    private String externalDeviceId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Val Tenant", "TEN-VAL-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("val-admin-9401", "val@example.com", "Val Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        externalDeviceId = "mqtt/val/dev-1";
        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-VAL-1",
                                  "externalDeviceId": "%s"
                                }
                                """,
                                SEED_MODEL_ID, externalDeviceId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        deviceId = UUID.fromString(
                objectMapper.readTree(device.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    void rejectsNegativeSequenceNumber() throws Exception {
        String measuredAt = Instant.parse("2026-01-03T10:00:00Z").toString();
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "msg-seq",
                                  "readingValue": 1,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s",
                                  "sequenceNumber": -1
                                }
                                """
                                        .formatted(externalDeviceId, measuredAt))
                        .with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsNonMonotonicSequenceNumber() throws Exception {
        String measuredAt1 = Instant.parse("2026-01-04T10:00:00Z").toString();
        String measuredAt2 = Instant.parse("2026-01-04T11:00:00Z").toString();
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "msg-seq-10",
                                  "readingValue": 10,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s",
                                  "sequenceNumber": 10
                                }
                                """
                                        .formatted(externalDeviceId, measuredAt1))
                        .with(csrf()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "msg-seq-8",
                                  "readingValue": 11,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s",
                                  "sequenceNumber": 8
                                }
                                """
                                        .formatted(externalDeviceId, measuredAt2))
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        MvcResult failures = mockMvc.perform(get("/api/v1/telemetry/ingestion-failures")
                        .param("deviceId", deviceId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(failures.getResponse().getContentAsString())
                        .get("content")
                        .get(0)
                        .get("failureCode")
                        .asText())
                .isEqualTo("NON_MONOTONIC_SEQUENCE");
    }

    @Test
    void rejectsNegativeReadingWithoutPersistingMeterReading() throws Exception {
        String measuredAt = Instant.parse("2026-01-02T10:00:00Z").toString();
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "msg-bad",
                                  "readingValue": -1,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s"
                                }
                                """
                                        .formatted(externalDeviceId, measuredAt))
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        MvcResult list = mockMvc.perform(get("/api/v1/telemetry/readings")
                        .param("deviceId", deviceId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(list.getResponse().getContentAsString())
                        .get("totalElements")
                        .asInt())
                .isZero();

        MvcResult failures = mockMvc.perform(get("/api/v1/telemetry/ingestion-failures")
                        .param("deviceId", deviceId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        var failurePage = objectMapper.readTree(failures.getResponse().getContentAsString());
        assertThat(failurePage.get("totalElements").asInt()).isEqualTo(1);
        assertThat(failurePage.get("content").get(0).get("failureCode").asText()).isEqualTo("NEGATIVE_READING");
    }
}
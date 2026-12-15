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
class TelemetryIngestionSummaryIntegrationTest extends PostgresIntegrationTest {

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
                .create("Sum Tenant", "TEN-SUM-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("sum-admin-01", "sum@example.com", "Sum Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        externalDeviceId = "mqtt/sum/device-1";
        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-SUM-1",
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
    void ingestionSummaryReflectsAcceptedReadingsAndLag() throws Exception {
        String measuredAt = Instant.parse("2026-05-01T08:00:00Z").toString();
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "sum-1",
                                  "readingValue": 50,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s"
                                }
                                """
                                        .formatted(externalDeviceId, measuredAt))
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
                                  "messageId": "sum-bad",
                                  "readingValue": -0.01,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s"
                                }
                                """
                                        .formatted(externalDeviceId, measuredAt))
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        MvcResult summary = mockMvc.perform(get("/api/v1/telemetry/ingestion-summary")
                        .param("deviceId", deviceId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();

        var body = objectMapper.readTree(summary.getResponse().getContentAsString());
        assertThat(body.get("acceptedReadingCount").asInt()).isEqualTo(1);
        assertThat(body.get("totalFailureCount").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(body.get("lastReadingReceivedAt").asText()).isNotBlank();
        assertThat(body.get("latestIngestLagSeconds").isNumber()).isTrue();
        assertThat(body.get("communicationStatus").asText()).isEqualTo("ONLINE");
        assertThat(body.get("lastSeenAt").asText()).isNotBlank();
    }

    @Test
    void filtersReadingsByMeasuredAtRange() throws Exception {
        postReading("range-a", "2026-06-01T10:00:00Z", "10");
        postReading("range-b", "2026-06-15T10:00:00Z", "20");
        postReading("range-c", "2026-07-01T10:00:00Z", "30");

        MvcResult filtered = mockMvc.perform(get("/api/v1/telemetry/readings")
                        .param("deviceId", deviceId.toString())
                        .param("measuredFrom", "2026-06-10T00:00:00Z")
                        .param("measuredTo", "2026-06-30T23:59:59Z")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(objectMapper
                        .readTree(filtered.getResponse().getContentAsString())
                        .get("totalElements")
                        .asInt())
                .isEqualTo(1);
    }

    @Test
    void consumptionIntervalsBetweenCumulativeReadings() throws Exception {
        postReading("cons-a", "2026-08-01T00:00:00Z", "100");
        postReading("cons-b", "2026-08-02T00:00:00Z", "115.5");
        postReading("cons-c", "2026-08-03T00:00:00Z", "120");

        MvcResult intervals = mockMvc.perform(get("/api/v1/telemetry/consumption-intervals")
                        .param("deviceId", deviceId.toString())
                        .param("measuredFrom", "2026-08-01T00:00:00Z")
                        .param("measuredTo", "2026-08-03T23:59:59Z")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();

        var list = objectMapper.readTree(intervals.getResponse().getContentAsString());
        assertThat(list).hasSize(2);
        assertThat(list.get(0).get("consumption").decimalValue()).isEqualByComparingTo("15.5");
        assertThat(list.get(1).get("consumption").decimalValue()).isEqualByComparingTo("4.5");
        assertThat(list.get(0).get("classification").asText()).isEqualTo("VALID");
        assertThat(list.get(0).get("billable").asBoolean()).isTrue();
    }

    @Test
    void negativeDeltaIntervalsExcludedFromBillableTotals() throws Exception {
        postReading("neg-a", "2026-09-01T00:00:00Z", "200");
        postReading("neg-b", "2026-09-02T00:00:00Z", "190");

        MvcResult intervals = mockMvc.perform(get("/api/v1/telemetry/consumption-intervals")
                        .param("deviceId", deviceId.toString())
                        .param("measuredFrom", "2026-09-01T00:00:00Z")
                        .param("measuredTo", "2026-09-02T23:59:59Z")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(intervals.getResponse().getContentAsString())
                        .get(0)
                        .get("classification")
                        .asText())
                .isEqualTo("NEGATIVE_DELTA");

        MvcResult totals = mockMvc.perform(get("/api/v1/telemetry/consumption-totals")
                        .param("deviceId", deviceId.toString())
                        .param("measuredFrom", "2026-09-01T00:00:00Z")
                        .param("measuredTo", "2026-09-02T23:59:59Z")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        var totalBody = objectMapper.readTree(totals.getResponse().getContentAsString());
        assertThat(totalBody.get("billableConsumption").decimalValue()).isEqualByComparingTo("0");
        assertThat(totalBody.get("anomalyIntervalCount").asInt()).isEqualTo(1);
    }

    private void postReading(String messageId, String measuredAt, String value) throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "%s",
                                  "readingValue": %s,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s"
                                }
                                """
                                        .formatted(externalDeviceId, messageId, value, measuredAt))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }
}
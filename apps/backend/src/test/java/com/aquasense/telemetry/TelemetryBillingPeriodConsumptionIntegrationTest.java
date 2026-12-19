package com.aquasense.telemetry;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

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
class TelemetryBillingPeriodConsumptionIntegrationTest extends PostgresIntegrationTest {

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
    private UUID billingPeriodId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Bp Tenant", "TEN-BP-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("bp-admin-01", "bp@example.com", "BP Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "May 2026",
                                  "startDate": "2026-05-01",
                                  "endDate": "2026-05-31"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        billingPeriodId = UUID.fromString(
                objectMapper.readTree(period.getResponse().getContentAsString()).get("id").asText());

        externalDeviceId = "mqtt/bp/device-1";
        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-BP-1",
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
    void consumptionTotalsByBillingPeriod() throws Exception {
        ingest("bp-1", 100, Instant.parse("2026-05-01T10:00:00Z"));
        ingest("bp-2", 103, Instant.parse("2026-05-15T10:00:00Z"));

        MvcResult totals = mockMvc.perform(get("/api/v1/telemetry/consumption-totals")
                        .param("deviceId", deviceId.toString())
                        .param("billingPeriodId", billingPeriodId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();

        var body = objectMapper.readTree(totals.getResponse().getContentAsString());
        assertThat(body.get("billingPeriodId").asText()).isEqualTo(billingPeriodId.toString());
        assertThat(body.get("billableConsumption").decimalValue()).isEqualByComparingTo("3");
    }

    @Test
    void totalsIncludeDeltasAcrossFetchBoundaryWhileDetailStaysBounded(
            @Autowired TransactionTemplate transactions,
            @Autowired TenantDatabaseSynchronization tenantDatabase,
            @Autowired JdbcTemplate jdbc) throws Exception {
        transactions.executeWithoutResult(status -> {
            tenantDatabase.setLocalTenant(tenantId);
            jdbc.update("""
                    INSERT INTO meter_readings
                        (tenant_id, device_id, message_id, reading_value, reading_unit, measured_at, validation_status)
                    SELECT ?, ?, 'window-' || n,
                           CASE n WHEN 500 THEN 490 WHEN 501 THEN 9999 ELSE n END, 'm3',
                           TIMESTAMPTZ '2026-05-02 00:00:00Z' + n * INTERVAL '1 minute',
                           CASE n WHEN 501 THEN 'QUARANTINED' WHEN 502 THEN 'CORRECTED' ELSE 'VALIDATED' END
                    FROM generate_series(0, 502) n
                    """, tenantId, deviceId);
        });

        var totals = readConsumption("consumption-totals");
        // 0..499, then a negative delta of 9, then 490..502 after ignoring quarantine.
        assertThat(totals.get("billableConsumption").decimalValue()).isEqualByComparingTo("511");
        assertThat(totals.get("excludedAnomalyVolume").decimalValue()).isEqualByComparingTo("9");
        assertThat(totals.get("billableIntervalCount").asLong()).isEqualTo(500);
        assertThat(totals.get("anomalyIntervalCount").asLong()).isEqualTo(1);
        assertThat(totals.get("totalIntervalCount").asLong()).isEqualTo(501);
        assertThat(readConsumption("consumption-intervals").size()).isEqualTo(499);
    }

    private com.fasterxml.jackson.databind.JsonNode readConsumption(String endpoint) throws Exception {
        var response = mockMvc.perform(get("/api/v1/telemetry/" + endpoint)
                        .param("deviceId", deviceId.toString())
                        .param("billingPeriodId", billingPeriodId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk()).andReturn().getResponse();
        return objectMapper.readTree(response.getContentAsString());
    }

    private void ingest(String messageId, double value, Instant measuredAt) throws Exception {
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
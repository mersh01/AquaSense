package com.aquasense.billing;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.billing.application.BillingBulkIssuanceJobAsyncExecutor;
import com.aquasense.billing.application.BillingBulkIssuanceJobService;
import com.aquasense.billing.application.UnknownBulkIssuanceJobException;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantContext;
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

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BillingBulkIssuanceJobIntegrationTest extends PostgresIntegrationTest {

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

    @Autowired
    private BillingBulkIssuanceJobService jobService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID tenantId;
    private UUID billingPeriodId;
    private UUID tariffPlanId;
    private UUID customerId;
    private UUID accountId;
    private UUID orgUnitId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Job", "TEN-JOB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("job-admin", "job@example.com", "Job Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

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
                                {"name":"Area","code":"AREA","levelId":"%s","status":"ACTIVE"}
                                """,
                                levelId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());

        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-JOB",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Job Customer"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        customerId = UUID.fromString(objectMapper
                .readTree(customer.getResponse().getContentAsString())
                .get("id")
                .asText());

        MvcResult accounts = mockMvc.perform(get("/api/v1/customers/{id}/accounts", customerId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());

        UUID connectionId = createConnection(customerId, accountId, orgUnitId, "SC-JOB");

        String externalDeviceId = "mqtt/job/device-1";
        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-JOB",
                                  "externalDeviceId": "%s"
                                }
                                """,
                                SEED_MODEL_ID, externalDeviceId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID deviceId = UUID.fromString(
                objectMapper.readTree(device.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceId": "%s",
                                  "serviceConnectionId": "%s"
                                }
                                """,
                                deviceId, connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated());

        ingest(externalDeviceId, "job-1", 10, Instant.parse("2026-12-01T10:00:00Z"));
        ingest(externalDeviceId, "job-2", 15, Instant.parse("2026-12-10T10:00:00Z"));

        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "December 2026",
                                  "startDate": "2026-12-01",
                                  "endDate": "2026-12-31"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        billingPeriodId = UUID.fromString(
                objectMapper.readTree(period.getResponse().getContentAsString()).get("id").asText());

        MvcResult tariff = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "name": "Job Tariff",
                                  "code": "JOB-T",
                                  "effectiveFrom": "2026-01-01T00:00:00Z",
                                  "unitPrice": 4.00,
                                  "fixedCharge": 1.00
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        tariffPlanId = UUID.fromString(objectMapper
                .readTree(tariff.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());
    }

    @Test
    void workerScopesTheFirstLookupRestoresContextAndDoesNotRepeatACompletedJob() throws Exception {
        createConnection(customerId, accountId, orgUnitId, "SC-JOB-2");
        createConnection(customerId, accountId, orgUnitId, "SC-JOB-3");
        createConnection(customerId, accountId, orgUnitId, "SC-JOB-4");
        UUID other = tenantManagementService
                .create("Other job", "TEN-JOB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        // Execute the worker body on this thread to inspect context after both exits.
        var worker = new BillingBulkIssuanceJobAsyncExecutor(jobService);
        try {
            TenantContext.setTenantId(tenantId);
            UUID jobId = jobService.createJob(tariffPlanId, billingPeriodId, 2, 3).getId();
            TenantContext.clear();
            assertThatThrownBy(() -> worker.runJob(other, jobId, null, null))
                    .isInstanceOf(UnknownBulkIssuanceJobException.class);
            assertThat(TenantContext.getTenantId()).isEmpty();
            TenantContext.setTenantId(tenantId);
            assertThat(jobService.get(jobId).getStatus()).isEqualTo("PENDING");
            TenantContext.setTenantId(other);
            worker.runJob(tenantId, jobId, null, null);
            assertThat(TenantContext.requireTenantId()).isEqualTo(other);
            worker.runJob(tenantId, jobId, null, null);
            TenantContext.setTenantId(tenantId);
            var completed = jobService.get(jobId);
            assertThat(completed.getStatus()).isEqualTo("COMPLETED");
            assertThat(completed.getConnectionsProcessed()).isEqualTo(3);
            assertThat(completed.getFailedCount()).isZero();
            var results = jobService.listResults(jobId, org.springframework.data.domain.PageRequest.of(0, 10));
            assertThat(results.getTotalElements()).isEqualTo(3);
            assertThat(results.getContent()).extracting("serviceConnectionId").doesNotHaveDuplicates();
        } finally {
            TenantContext.clear();
        }
    }

    @Test
    void resumeReclaimsStaleHeartbeatAndAssignsNewWorker() throws Exception {
        TenantContext.setTenantId(tenantId);
        UUID jobId = jobService.createJob(tariffPlanId, billingPeriodId, 50, 500).getId();
        TenantContext.clear();
        UUID oldWorker = UUID.randomUUID();
        jdbcTemplate.update(
                """
                UPDATE billing_bulk_issuance_jobs
                SET status = 'RUNNING',
                    started_at = NOW(),
                    last_heartbeat_at = NOW() - INTERVAL '10 minutes',
                    active_worker_id = ?
                WHERE id = ?
                """,
                oldWorker,
                jobId);

        mockMvc.perform(post("/api/v1/billing/bulk-issuance-jobs/{jobId}/resume", jobId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(csrf()))
                .andExpect(status().isOk());

        UUID newWorker = jdbcTemplate.queryForObject(
                "SELECT active_worker_id FROM billing_bulk_issuance_jobs WHERE id = ?", UUID.class, jobId);
        Instant heartbeat = jdbcTemplate.queryForObject(
                "SELECT last_heartbeat_at FROM billing_bulk_issuance_jobs WHERE id = ?", Instant.class, jobId);
        assertThat(newWorker).isNotNull().isNotEqualTo(oldWorker);
        assertThat(heartbeat).isAfter(Instant.now().minusSeconds(60));
    }

    @Test
    void runsBulkIssuanceJobAndPersistsResults() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/billing/bulk-issuance-jobs")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "tariffPlanId": "%s",
                                  "billingPeriodId": "%s",
                                  "pageSize": 50,
                                  "maxConnections": 100
                                }
                                """,
                                tariffPlanId, billingPeriodId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        var jobBody = objectMapper.readTree(created.getResponse().getContentAsString());
        assertThat(jobBody.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(jobBody.get("issuedCount").asInt()).isEqualTo(1);
        UUID jobId = UUID.fromString(jobBody.get("id").asText());

        MvcResult results = mockMvc.perform(get("/api/v1/billing/bulk-issuance-jobs/{id}/results", jobId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();

        var resultsBody = objectMapper.readTree(results.getResponse().getContentAsString());
        assertThat(resultsBody.get("totalElements").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(resultsBody.get("content").get(0).get("connectionNumber").asText()).isNotBlank();
    }

    @Test
    void runsBulkIssuanceJobAsynchronously() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/billing/bulk-issuance-jobs")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "tariffPlanId": "%s",
                                  "billingPeriodId": "%s",
                                  "pageSize": 50,
                                  "maxConnections": 100,
                                  "asyncJob": true
                                }
                                """,
                                tariffPlanId, billingPeriodId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        var jobBody = objectMapper.readTree(created.getResponse().getContentAsString());
        assertThat(jobBody.get("status").asText()).isEqualTo("PENDING");
        UUID jobId = UUID.fromString(jobBody.get("id").asText());

        String terminalStatus = null;
        for (int attempt = 0; attempt < 50; attempt++) {
            Thread.sleep(100);
            MvcResult polled = mockMvc.perform(get("/api/v1/billing/bulk-issuance-jobs/{id}", jobId)
                            .with(TenantTestAuthentication.memberOfTenant(tenantId))
                            .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                    .andExpect(status().isOk())
                    .andReturn();
            terminalStatus =
                    objectMapper.readTree(polled.getResponse().getContentAsString()).get("status").asText();
            if ("COMPLETED".equals(terminalStatus) || "FAILED".equals(terminalStatus)) {
                var finalJob = objectMapper.readTree(polled.getResponse().getContentAsString());
                assertThat(finalJob.get("issuedCount").asInt()).isEqualTo(1);
                assertThat(finalJob.get("failedCount").asInt()).isZero();
                break;
            }
        }

        assertThat(terminalStatus).isEqualTo("COMPLETED");
    }

    private UUID createConnection(UUID customerId, UUID accountId, UUID orgUnitId, String number)
            throws Exception {
        MvcResult connection = mockMvc.perform(post("/api/v1/service-connections")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "accountId": "%s",
                                  "organizationUnitId": "%s",
                                  "connectionNumber": "%s",
                                  "serviceType": "POTABLE_WATER"
                                }
                                """,
                                customerId, accountId, orgUnitId, number))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(connection.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    private void ingest(String externalDeviceId, String messageId, double value, Instant measuredAt)
            throws Exception {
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
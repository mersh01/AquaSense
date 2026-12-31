package com.aquasense.payment;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.payment.application.ManualPaymentRecordingService;
import com.aquasense.payment.application.PaymentAllocationService;
import com.aquasense.billing.api.InvoiceAllocationExceedsBalanceDueException;
import com.aquasense.payment.application.PaymentRefundService;
import com.aquasense.payment.application.PaymentRefundNotPendingException;
import com.aquasense.payment.application.PaymentUnappliedBalanceException;
import com.aquasense.payment.application.RefundExceedsAvailableException;
import com.aquasense.payment.infrastructure.PaymentRefundRepository;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.security.Roles;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentRefundConcurrencyIntegrationTest extends PostgresIntegrationTest {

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
    private ManualPaymentRecordingService manualPaymentRecordingService;

    @Autowired
    private PaymentRefundService paymentRefundService;

    @Autowired
    private PaymentAllocationService paymentAllocationService;

    @Autowired
    private PaymentRefundRepository paymentRefundRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private UUID tenantId;
    private UUID customerId;
    private UUID invoiceA;
    private UUID invoiceB;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create(
                        "Refund Race",
                        "TEN-RRC-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("rrc-admin", "rrc@example.com", "RRC Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        bootstrapCustomerAndInvoices();
    }

    @Test
    void concurrentUnappliedRefundsCannotExceedPaymentBalance() throws Exception {
        UUID paymentId = recordUnappliedPayment(new BigDecimal("15.00"));
        UUID localTenantId = tenantId;
        BigDecimal slice = new BigDecimal("10.00");
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger rejectedCount = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch started = new CountDownLatch(1);
        var authentication = authAs(tenantId, "rrc-admin");

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 2; i++) {
                int attempt = i;
                pool.submit(() -> runRefund(
                        localTenantId,
                        paymentId,
                        slice,
                        "idem-rrc-" + attempt,
                        authentication,
                        ready,
                        started,
                        successCount,
                        rejectedCount));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            started.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(rejectedCount.get()).isEqualTo(1);
    }

    @Test
    void concurrentApprovalsOnlyCompleteOneRefund() throws Exception {
        TenantFixture fixture = createApprovalFixture();
        AllocatedPayment allocated = recordFullyAllocatedPayment(fixture);
        UUID refundId = requestPendingRefund(fixture, allocated);

        UUID localTenantId = fixture.tenantId();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger rejectedCount = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch started = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            pool.submit(() -> runApprove(
                    localTenantId,
                    allocated.paymentId(),
                    refundId,
                    authAs(localTenantId, "rrc-checker-a"),
                    ready,
                    started,
                    successCount,
                    rejectedCount));
            pool.submit(() -> runApprove(
                    localTenantId,
                    allocated.paymentId(),
                    refundId,
                    authAs(localTenantId, "rrc-checker-b"),
                    ready,
                    started,
                    successCount,
                    rejectedCount));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            started.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(rejectedCount.get()).isEqualTo(1);
    }

    @Test
    void concurrentApproveAndRejectLeaveExactlyOneOutcome() throws Exception {
        TenantFixture fixture = createApprovalFixture();
        AllocatedPayment allocated = recordFullyAllocatedPayment(fixture);
        UUID refundId = requestPendingRefund(fixture, allocated);

        UUID localTenantId = fixture.tenantId();
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger rejectedCount = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch started = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            pool.submit(() -> runApprove(
                    localTenantId,
                    allocated.paymentId(),
                    refundId,
                    authAs(localTenantId, "rrc-checker-a"),
                    ready,
                    started,
                    successCount,
                    rejectedCount));
            pool.submit(() -> runReject(
                    localTenantId,
                    allocated.paymentId(),
                    refundId,
                    authAs(localTenantId, "rrc-checker-b"),
                    ready,
                    started,
                    successCount,
                    rejectedCount));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            started.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(rejectedCount.get()).isEqualTo(1);
    }

    @Test
    void concurrentRefundAndAllocationCannotOverdrawUnappliedBalance() throws Exception {
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "settings": {
                                    "general": {
                                      "paymentRefundsRequireApproval": true
                                    }
                                  }
                                }
                                """))
                .andExpect(status().isOk());
        UUID paymentId = recordUnappliedPayment(new BigDecimal("15.00"));
        UUID localTenantId = tenantId;
        UUID localInvoiceA = invoiceA;
        BigDecimal slice = new BigDecimal("10.00");
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger rejectedCount = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch started = new CountDownLatch(1);
        var authentication = authAs(tenantId, "rrc-admin");

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            pool.submit(() -> runAllocation(
                    localTenantId,
                    paymentId,
                    localInvoiceA,
                    slice,
                    authentication,
                    ready,
                    started,
                    successCount,
                    rejectedCount));
            pool.submit(() -> runRefund(
                    localTenantId,
                    paymentId,
                    slice,
                    "idem-rrc-alloc",
                    authentication,
                    ready,
                    started,
                    successCount,
                    rejectedCount));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            started.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(successCount.get() + rejectedCount.get()).isEqualTo(2);
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(rejectedCount.get()).isEqualTo(1);
    }

    private void runRefund(
            UUID tenantId,
            UUID paymentId,
            BigDecimal amount,
            String idempotencyKey,
            UsernamePasswordAuthenticationToken authentication,
            CountDownLatch ready,
            CountDownLatch started,
            AtomicInteger successCount,
            AtomicInteger rejectedCount) {
        ready.countDown();
        try {
            started.await(10, TimeUnit.SECONDS);
            transactionTemplate.executeWithoutResult(status -> {
                TenantContext.setTenantId(tenantId);
                SecurityContextHolder.getContext().setAuthentication(authentication);
                try {
                    paymentRefundService.refund(
                            paymentId,
                            new PaymentRefundService.RefundCommand(
                                    amount, "Concurrent refund", idempotencyKey, List.of()));
                    successCount.incrementAndGet();
                } catch (RefundExceedsAvailableException ex) {
                    rejectedCount.incrementAndGet();
                } finally {
                    SecurityContextHolder.clearContext();
                    TenantContext.clear();
                }
            });
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private void runAllocation(
            UUID tenantId,
            UUID paymentId,
            UUID invoiceId,
            BigDecimal amount,
            UsernamePasswordAuthenticationToken authentication,
            CountDownLatch ready,
            CountDownLatch started,
            AtomicInteger successCount,
            AtomicInteger rejectedCount) {
        ready.countDown();
        try {
            started.await(10, TimeUnit.SECONDS);
            transactionTemplate.executeWithoutResult(status -> {
                TenantContext.setTenantId(tenantId);
                SecurityContextHolder.getContext().setAuthentication(authentication);
                try {
                    paymentAllocationService.allocateUnapplied(paymentId, invoiceId, amount);
                    successCount.incrementAndGet();
                } catch (PaymentUnappliedBalanceException
                        | InvoiceAllocationExceedsBalanceDueException
                        | IllegalArgumentException ex) {
                    rejectedCount.incrementAndGet();
                } finally {
                    SecurityContextHolder.clearContext();
                    TenantContext.clear();
                }
            });
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private void runApprove(
            UUID tenantId,
            UUID paymentId,
            UUID refundId,
            UsernamePasswordAuthenticationToken authentication,
            CountDownLatch ready,
            CountDownLatch started,
            AtomicInteger successCount,
            AtomicInteger rejectedCount) {
        ready.countDown();
        try {
            started.await(10, TimeUnit.SECONDS);
            transactionTemplate.executeWithoutResult(status -> {
                TenantContext.setTenantId(tenantId);
                SecurityContextHolder.getContext().setAuthentication(authentication);
                try {
                    paymentRefundService.approve(paymentId, refundId);
                    successCount.incrementAndGet();
                } catch (PaymentRefundNotPendingException ex) {
                    rejectedCount.incrementAndGet();
                } finally {
                    SecurityContextHolder.clearContext();
                    TenantContext.clear();
                }
            });
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private void runReject(
            UUID tenantId,
            UUID paymentId,
            UUID refundId,
            UsernamePasswordAuthenticationToken authentication,
            CountDownLatch ready,
            CountDownLatch started,
            AtomicInteger successCount,
            AtomicInteger rejectedCount) {
        ready.countDown();
        try {
            started.await(10, TimeUnit.SECONDS);
            transactionTemplate.executeWithoutResult(status -> {
                TenantContext.setTenantId(tenantId);
                SecurityContextHolder.getContext().setAuthentication(authentication);
                try {
                    paymentRefundService.reject(paymentId, refundId, "Denied concurrently");
                    successCount.incrementAndGet();
                } catch (PaymentRefundNotPendingException ex) {
                    rejectedCount.incrementAndGet();
                } finally {
                    SecurityContextHolder.clearContext();
                    TenantContext.clear();
                }
            });
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }

    private TenantFixture createApprovalFixture() throws Exception {
        UUID approvalTenant = tenantManagementService
                .create(
                        "Refund Appr",
                        "TEN-RRCA-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        var maker = userIdentityService.findOrCreate("rrc-maker", "rrc-maker@example.com", "Maker");
        var checkerA = userIdentityService.findOrCreate("rrc-checker-a", "checker-a@example.com", "Checker A");
        var checkerB = userIdentityService.findOrCreate("rrc-checker-b", "checker-b@example.com", "Checker B");
        tenantMembershipService.grantMembership(approvalTenant, maker.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(
                approvalTenant, checkerA.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(
                approvalTenant, checkerB.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenantAs(approvalTenant, "rrc-maker"))
                        .with(TenantTestAuthentication.withTenantHeader(approvalTenant))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "settings": {
                                    "general": {
                                      "paymentRefundsRequireApproval": true
                                    }
                                  }
                                }
                                """))
                .andExpect(status().isOk());
        return bootstrapCustomerAndInvoices(approvalTenant);
    }

    private AllocatedPayment recordFullyAllocatedPayment(TenantFixture fixture) throws Exception {
        TenantContext.setTenantId(fixture.tenantId());
        try {
            SecurityContextHolder.getContext().setAuthentication(authAs(fixture.tenantId(), "rrc-maker"));
            BigDecimal total = fetchInvoiceTotal(fixture.tenantId(), fixture.invoiceId());
            TenantContext.setTenantId(fixture.tenantId());
            SecurityContextHolder.getContext().setAuthentication(authAs(fixture.tenantId(), "rrc-maker"));
            var recorded = manualPaymentRecordingService.recordManualPayment(
                    new ManualPaymentRecordingService.RecordManualPaymentCommand(
                            fixture.customerId(),
                            total,
                            "ETB",
                            "RCPT-RRC-" + UUID.randomUUID(),
                            "idem-rrc-full-" + fixture.tenantId(),
                            Instant.now(),
                            List.of(new ManualPaymentRecordingService.AllocationCommand(
                                    fixture.invoiceId(), total))));
            return new AllocatedPayment(recorded.payment().getId(), fixture.invoiceId(), total);
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
        }
    }

    private UUID requestPendingRefund(TenantFixture fixture, AllocatedPayment allocated) {
        TenantContext.setTenantId(fixture.tenantId());
        try {
            SecurityContextHolder.getContext().setAuthentication(authAs(fixture.tenantId(), "rrc-maker"));
            paymentRefundService.refund(
                    allocated.paymentId(),
                    new PaymentRefundService.RefundCommand(
                            allocated.allocatedAmount(),
                            "Pending concurrent approval",
                            "idem-pending-" + fixture.tenantId(),
                            List.of(new PaymentRefundService.RefundAllocationCommand(
                                    allocated.invoiceId(), allocated.allocatedAmount()))));
            return paymentRefundRepository
                    .findByTenantIdAndPaymentTransactionIdOrderByRefundedAtAsc(
                            fixture.tenantId(), allocated.paymentId())
                    .get(0)
                    .getId();
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
        }
    }

    private UUID recordUnappliedPayment(BigDecimal amount) {
        TenantContext.setTenantId(tenantId);
        try {
            SecurityContextHolder.getContext().setAuthentication(authAs(tenantId, "rrc-admin"));
            var recorded = manualPaymentRecordingService.recordManualPayment(
                    new ManualPaymentRecordingService.RecordManualPaymentCommand(
                            customerId,
                            amount,
                            "ETB",
                            "RCPT-UA-" + UUID.randomUUID(),
                            "idem-ua-" + UUID.randomUUID(),
                            Instant.now(),
                            List.of()));
            return recorded.payment().getId();
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
        }
    }

    private UsernamePasswordAuthenticationToken authAs(UUID tenant, String principal) {
        return new UsernamePasswordAuthenticationToken(
                principal,
                "n/a",
                List.of(new SimpleGrantedAuthority(Roles.tenantAuthority(tenant))));
    }

    private record TenantFixture(UUID tenantId, UUID customerId, UUID invoiceId, UUID secondaryInvoiceId) {}

    private record AllocatedPayment(UUID paymentId, UUID invoiceId, BigDecimal allocatedAmount) {}

    private void bootstrapCustomerAndInvoices() throws Exception {
        TenantFixture fixture = bootstrapCustomerAndInvoices(tenantId);
        customerId = fixture.customerId();
        invoiceA = fixture.invoiceId();
        invoiceB = fixture.secondaryInvoiceId();
    }

    private TenantFixture bootstrapCustomerAndInvoices(UUID tenant) throws Exception {
        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenant))
                        .with(TenantTestAuthentication.withTenantHeader(tenant))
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
                        .with(TenantTestAuthentication.memberOfTenant(tenant))
                        .with(TenantTestAuthentication.withTenantHeader(tenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"name":"Central","code":"CTR","levelId":"%s","status":"ACTIVE"}
                                """,
                                levelId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());
        UUID localCustomerId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/customers")
                                .with(TenantTestAuthentication.memberOfTenant(tenant))
                                .with(TenantTestAuthentication.withTenantHeader(tenant))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "customerNumber": "CUS-%s",
                                          "customerType": "INDIVIDUAL",
                                          "fullName": "RRC Customer"
                                        }
                                        """,
                                        tenant.toString().substring(0, 8)))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());
        UUID accountId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(get("/api/v1/customers/{id}/accounts", localCustomerId)
                                .with(TenantTestAuthentication.memberOfTenant(tenant))
                                .with(TenantTestAuthentication.withTenantHeader(tenant)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get(0)
                .get("id")
                .asText());
        UUID connectionA =
                createConnection(tenant, localCustomerId, orgUnitId, accountId, "SC-RRC-A-" + tenant.toString().substring(0, 4));
        UUID connectionB =
                createConnection(tenant, localCustomerId, orgUnitId, accountId, "SC-RRC-B-" + tenant.toString().substring(0, 4));
        seedTelemetry(tenant, connectionA, "mqtt/rrc/a/" + tenant, "SN-RRC-A-" + tenant.toString().substring(0, 4));
        seedTelemetry(tenant, connectionB, "mqtt/rrc/b/" + tenant, "SN-RRC-B-" + tenant.toString().substring(0, 4));
        UUID billingPeriodId = createBillingPeriodWithTenant(tenant);
        UUID tariffPlanId = createTariffPlanWithTenant(tenant);
        UUID localInvoiceA = issueInvoice(tenant, tariffPlanId, billingPeriodId, connectionA);
        UUID localInvoiceB = issueInvoice(tenant, tariffPlanId, billingPeriodId, connectionB);
        return new TenantFixture(tenant, localCustomerId, localInvoiceA, localInvoiceB);
    }

    private UUID createConnection(
            UUID tenant, UUID customer, UUID orgUnitId, UUID accountId, String number) throws Exception {
        return UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/service-connections")
                                .with(TenantTestAuthentication.memberOfTenant(tenant))
                                .with(TenantTestAuthentication.withTenantHeader(tenant))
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
                                        customer, accountId, orgUnitId, number))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());
    }

    private void seedTelemetry(UUID tenant, UUID connectionId, String externalDeviceId, String serial)
            throws Exception {
        UUID deviceId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/devices")
                                .with(TenantTestAuthentication.memberOfTenant(tenant))
                                .with(TenantTestAuthentication.withTenantHeader(tenant))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "deviceModelId": "%s",
                                          "serialNumber": "%s",
                                          "externalDeviceId": "%s"
                                        }
                                        """,
                                        SEED_MODEL_ID, serial, externalDeviceId))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());
        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenant))
                        .with(TenantTestAuthentication.withTenantHeader(tenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceId": "%s", "serviceConnectionId": "%s"}
                                """,
                                deviceId, connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated());
        ingest(tenant, externalDeviceId, serial + "-1", 1, Instant.parse("2026-09-01T10:00:00Z"));
        ingest(tenant, externalDeviceId, serial + "-2", 3, Instant.parse("2026-09-10T10:00:00Z"));
    }

    private void ingest(UUID tenant, String externalDeviceId, String messageId, double value, Instant at)
            throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenant))
                        .with(TenantTestAuthentication.withTenantHeader(tenant))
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
                                        .formatted(externalDeviceId, messageId, value, at))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    private UUID createBillingPeriodWithTenant(UUID tenant) throws Exception {
        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenant))
                        .with(TenantTestAuthentication.withTenantHeader(tenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "September 2026",
                                  "startDate": "2026-09-01",
                                  "endDate": "2026-09-30"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(period.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createTariffPlanWithTenant(UUID tenant) throws Exception {
        MvcResult tariff = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenant))
                        .with(TenantTestAuthentication.withTenantHeader(tenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Flat",
                                  "code": "FLAT-RRC",
                                  "effectiveFrom": "2026-01-01T00:00:00Z",
                                  "unitPrice": 4.00,
                                  "fixedCharge": 1.00
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(tariff.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());
    }

    private UUID issueInvoice(UUID tenant, UUID tariffPlanId, UUID billingPeriodId, UUID connectionId) throws Exception {
        MvcResult issued = mockMvc.perform(post("/api/v1/billing/invoices")
                        .with(TenantTestAuthentication.memberOfTenant(tenant))
                        .with(TenantTestAuthentication.withTenantHeader(tenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "tariffPlanId": "%s",
                                  "billingPeriodId": "%s",
                                  "serviceConnectionId": "%s"
                                }
                                """,
                                tariffPlanId, billingPeriodId, connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(issued.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    private BigDecimal fetchInvoiceTotal(UUID tenant, UUID invoiceId) throws Exception {
        MvcResult invoice = mockMvc.perform(get("/api/v1/billing/invoices/{id}", invoiceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenant))
                        .with(TenantTestAuthentication.withTenantHeader(tenant)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(invoice.getResponse().getContentAsString()).get("totalAmount").decimalValue();
    }
}
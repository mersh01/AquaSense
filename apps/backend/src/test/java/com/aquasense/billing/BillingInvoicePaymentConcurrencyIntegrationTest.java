package com.aquasense.billing;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.billing.api.BillingInvoicePaymentApi;
import com.aquasense.billing.api.InvoiceAllocationExceedsBalanceDueException;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import com.aquasense.payment.application.InvalidPaymentAllocationException;
import com.aquasense.payment.application.ManualPaymentRecordingService;
import com.aquasense.shared.security.Roles;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BillingInvoicePaymentConcurrencyIntegrationTest extends PostgresIntegrationTest {

    static final UUID SEED_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Autowired
    private BillingInvoicePaymentApi billingInvoicePaymentApi;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private ManualPaymentRecordingService manualPaymentRecordingService;

    private UUID tenantId;
    private UUID customerId;
    private UUID invoiceId;
    private String externalDeviceId;
    private RequestPostProcessor tenantAdmin;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create(
                        "Pay Race",
                        "TEN-RACE-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("race-admin", "race@example.com", "Race Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantAdmin = TenantTestAuthentication.memberOfTenant(tenantId);

        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(tenantAdmin)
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
                        .with(tenantAdmin)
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
        UUID orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());

        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(tenantAdmin)
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-RACE",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Race Customer"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        customerId = UUID.fromString(
                objectMapper.readTree(customer.getResponse().getContentAsString()).get("id").asText());

        MvcResult accounts = mockMvc.perform(get("/api/v1/customers/{id}/accounts", customerId)
                        .with(tenantAdmin)
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());

        MvcResult connection = mockMvc.perform(post("/api/v1/service-connections")
                        .with(tenantAdmin)
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "accountId": "%s",
                                  "organizationUnitId": "%s",
                                  "connectionNumber": "SC-RACE",
                                  "serviceType": "POTABLE_WATER"
                                }
                                """,
                                customerId, accountId, orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID connectionId = UUID.fromString(
                objectMapper.readTree(connection.getResponse().getContentAsString()).get("id").asText());

        externalDeviceId = "mqtt/race/device-1";
        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(tenantAdmin)
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-RACE",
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
                        .with(tenantAdmin)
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

        ingest("race-1", 5, Instant.parse("2026-08-01T10:00:00Z"));
        ingest("race-2", 7, Instant.parse("2026-08-12T10:00:00Z"));

        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(tenantAdmin)
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "August 2026",
                                  "startDate": "2026-08-01",
                                  "endDate": "2026-08-31"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID billingPeriodId = UUID.fromString(
                objectMapper.readTree(period.getResponse().getContentAsString()).get("id").asText());

        MvcResult tariff = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(tenantAdmin)
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Flat",
                                  "code": "FLAT-RACE",
                                  "effectiveFrom": "2026-01-01T00:00:00Z",
                                  "unitPrice": 5.00,
                                  "fixedCharge": 2.00
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID tariffPlanId = UUID.fromString(objectMapper
                .readTree(tariff.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());

        MvcResult issued = mockMvc.perform(post("/api/v1/billing/invoices")
                        .with(tenantAdmin)
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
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

        invoiceId = UUID.fromString(objectMapper
                .readTree(issued.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    @Test
    void concurrentManualPaymentsCannotOverpaySameInvoice() throws Exception {
        UUID localTenantId = tenantId;
        UUID localInvoiceId = invoiceId;
        UUID localCustomerId = customerId;
        BigDecimal balanceDue = transactionTemplate.execute(status -> {
            TenantContext.setTenantId(localTenantId);
            try {
                var invoice = invoiceRepository
                        .findByTenantIdAndId(localTenantId, localInvoiceId)
                        .orElseThrow();
                return invoice.getTotalAmount().subtract(invoice.getPaidAmount());
            } finally {
                TenantContext.clear();
            }
        });
        BigDecimal partial = balanceDue.subtract(new BigDecimal("0.01"));
        assertThat(partial.compareTo(BigDecimal.ZERO)).isGreaterThan(0);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger rejectedCount = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch started = new CountDownLatch(1);

        var authentication = new UsernamePasswordAuthenticationToken(
                "race-admin",
                "n/a",
                List.of(new SimpleGrantedAuthority(Roles.tenantAuthority(localTenantId))));

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 2; i++) {
                int attempt = i;
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        started.await(10, TimeUnit.SECONDS);
                        transactionTemplate.executeWithoutResult(status -> {
                            TenantContext.setTenantId(localTenantId);
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                            try {
                                manualPaymentRecordingService.recordManualPayment(
                                        new ManualPaymentRecordingService.RecordManualPaymentCommand(
                                                localCustomerId,
                                                partial,
                                                "ETB",
                                                "RCPT-RACE-" + attempt,
                                                "idem-race-" + attempt,
                                                Instant.now(),
                                                List.of(new ManualPaymentRecordingService.AllocationCommand(
                                                        localInvoiceId, partial))));
                                successCount.incrementAndGet();
                            } catch (InvoiceAllocationExceedsBalanceDueException
                                    | InvalidPaymentAllocationException ex) {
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
                });
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            started.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(rejectedCount.get()).isEqualTo(1);

        BigDecimal paidAmount = transactionTemplate.execute(status -> invoiceRepository
                .findByTenantIdAndId(localTenantId, localInvoiceId)
                .orElseThrow()
                .getPaidAmount());
        assertThat(paidAmount).isEqualByComparingTo(partial);
    }

    @Test
    void concurrentAllocationsCannotLoseUpdatesOrOverpay() throws Exception {
        UUID localTenantId = tenantId;
        UUID localInvoiceId = invoiceId;
        UUID localCustomerId = customerId;
        BigDecimal balanceDue = transactionTemplate.execute(status -> {
            TenantContext.setTenantId(localTenantId);
            try {
                var invoice = invoiceRepository
                        .findByTenantIdAndId(localTenantId, localInvoiceId)
                        .orElseThrow();
                return invoice.getTotalAmount().subtract(invoice.getPaidAmount());
            } finally {
                TenantContext.clear();
            }
        });
        BigDecimal partial = balanceDue.subtract(new BigDecimal("0.01"));
        assertThat(partial.compareTo(BigDecimal.ZERO)).isGreaterThan(0);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger rejectedCount = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch started = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 2; i++) {
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        started.await(10, TimeUnit.SECONDS);
                        transactionTemplate.executeWithoutResult(status -> {
                            TenantContext.setTenantId(localTenantId);
                            try {
                                billingInvoicePaymentApi.applyPaymentAllocation(
                                        localTenantId, localInvoiceId, localCustomerId, "ETB", partial);
                                successCount.incrementAndGet();
                            } catch (InvoiceAllocationExceedsBalanceDueException ex) {
                                rejectedCount.incrementAndGet();
                            } finally {
                                TenantContext.clear();
                            }
                        });
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(ex);
                    }
                });
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            started.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(rejectedCount.get()).isEqualTo(1);

        BigDecimal paidAmount = transactionTemplate.execute(status -> invoiceRepository
                .findByTenantIdAndId(localTenantId, localInvoiceId)
                .orElseThrow()
                .getPaidAmount());
        assertThat(paidAmount).isEqualByComparingTo(partial);
    }

    private void ingest(String messageId, double value, Instant measuredAt) throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(tenantAdmin)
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
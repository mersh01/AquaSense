package com.aquasense.payment;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.billing.api.InvoiceAllocationExceedsBalanceDueException;
import com.aquasense.payment.application.PaymentAllocationService;
import com.aquasense.payment.application.PaymentUnappliedBalanceException;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentUnappliedAllocationConcurrencyIntegrationTest extends PostgresIntegrationTest {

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
    private PaymentAllocationService paymentAllocationService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private UUID tenantId;
    private UUID customerId;
    private UUID invoiceA;
    private UUID invoiceB;
    private UUID paymentId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create(
                        "Unapp Race",
                        "TEN-UAR-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("uar-admin", "uar@example.com", "UAR Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        UUID levelId = createOrgLevel();
        UUID orgUnitId = createOrgUnit(levelId);
        customerId = createCustomer();
        UUID accountId = fetchAccountId(customerId);
        UUID connectionA = createConnection(orgUnitId, accountId, "SC-UAR-A");
        UUID connectionB = createConnection(orgUnitId, accountId, "SC-UAR-B");
        seedDevicesAndTelemetry(connectionA, connectionB);
        UUID billingPeriodId = createBillingPeriod();
        UUID tariffPlanId = createTariffPlan();
        invoiceA = issueInvoice(tariffPlanId, billingPeriodId, connectionA);
        invoiceB = issueInvoice(tariffPlanId, billingPeriodId, connectionB);

        MvcResult payment = mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "amount": 15.00,
                                  "providerReference": "RCPT-UAR-POOL",
                                  "allocations": []
                                }
                                """,
                                customerId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        paymentId = UUID.fromString(objectMapper
                .readTree(payment.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    @Test
    void concurrentUnappliedAllocationsCannotExceedPaymentBalance() throws Exception {
        UUID localTenantId = tenantId;
        UUID localPaymentId = paymentId;
        UUID localInvoiceA = invoiceA;
        UUID localInvoiceB = invoiceB;
        BigDecimal invoiceBalanceA = fetchInvoiceBalance(localInvoiceA);
        BigDecimal invoiceBalanceB = fetchInvoiceBalance(localInvoiceB);
        BigDecimal slice = new BigDecimal("8.00");
        assertThat(invoiceBalanceA.compareTo(slice)).isGreaterThanOrEqualTo(0);
        assertThat(invoiceBalanceB.compareTo(slice)).isGreaterThanOrEqualTo(0);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger rejectedCount = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch started = new CountDownLatch(1);

        var authentication = new UsernamePasswordAuthenticationToken(
                "uar-admin",
                "n/a",
                List.of(new SimpleGrantedAuthority(Roles.tenantAuthority(localTenantId))));

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            pool.submit(runAllocation(localTenantId, localPaymentId, localInvoiceA, slice, authentication, ready, started, successCount, rejectedCount));
            pool.submit(runAllocation(localTenantId, localPaymentId, localInvoiceB, slice, authentication, ready, started, successCount, rejectedCount));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            started.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        }

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(rejectedCount.get()).isEqualTo(1);

        MvcResult detail = mockMvc.perform(get("/api/v1/payments/{id}", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        var body = objectMapper.readTree(detail.getResponse().getContentAsString());
        assertThat(body.get("unappliedAmount").decimalValue()).isEqualByComparingTo("7.00");
        assertThat(body.get("allocations")).hasSize(1);
    }

    private Runnable runAllocation(
            UUID tenantId,
            UUID paymentId,
            UUID invoiceId,
            BigDecimal amount,
            UsernamePasswordAuthenticationToken authentication,
            CountDownLatch ready,
            CountDownLatch started,
            AtomicInteger successCount,
            AtomicInteger rejectedCount) {
        return () -> {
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
                            | InvoiceAllocationExceedsBalanceDueException ex) {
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
        };
    }

    private UUID createOrgLevel() throws Exception {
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
        return UUID.fromString(
                objectMapper.readTree(level.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createOrgUnit(UUID levelId) throws Exception {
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
        return UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createCustomer() throws Exception {
        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-UAR",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "UAR Customer"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(customer.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID fetchAccountId(UUID customerId) throws Exception {
        MvcResult accounts = mockMvc.perform(get("/api/v1/customers/{id}/accounts", customerId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());
    }

    private UUID createConnection(UUID orgUnitId, UUID accountId, String connectionNumber) throws Exception {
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
                                customerId, accountId, orgUnitId, connectionNumber))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(connection.getResponse().getContentAsString()).get("id").asText());
    }

    private void seedDevicesAndTelemetry(UUID connectionA, UUID connectionB) throws Exception {
        ingest(connectionA, "mqtt/uar/a", "SN-UAR-A", "uar-a-1", 1, Instant.parse("2026-09-01T10:00:00Z"));
        ingest(connectionA, "mqtt/uar/a", "SN-UAR-A", "uar-a-2", 3, Instant.parse("2026-09-10T10:00:00Z"));
        ingest(connectionB, "mqtt/uar/b", "SN-UAR-B", "uar-b-1", 2, Instant.parse("2026-09-01T10:00:00Z"));
        ingest(connectionB, "mqtt/uar/b", "SN-UAR-B", "uar-b-2", 5, Instant.parse("2026-09-10T10:00:00Z"));
    }

    private BigDecimal fetchInvoiceBalance(UUID invoiceId) throws Exception {
        MvcResult invoice = mockMvc.perform(get("/api/v1/billing/invoices/{id}", invoiceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        var node = objectMapper.readTree(invoice.getResponse().getContentAsString());
        return node.get("totalAmount")
                .decimalValue()
                .subtract(node.get("paidAmount").decimalValue());
    }

    private UUID createBillingPeriod() throws Exception {
        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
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

    private UUID createTariffPlan() throws Exception {
        MvcResult tariff = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Flat",
                                  "code": "FLAT-UAR",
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

    private UUID issueInvoice(UUID tariffPlanId, UUID billingPeriodId, UUID connectionId) throws Exception {
        MvcResult issued = mockMvc.perform(post("/api/v1/billing/invoices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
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
        return UUID.fromString(objectMapper
                .readTree(issued.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    private void ingest(
            UUID connectionId,
            String externalDeviceId,
            String serial,
            String messageId,
            double value,
            Instant measuredAt)
            throws Exception {
        if (messageId.endsWith("-1")) {
            MvcResult device = mockMvc.perform(post("/api/v1/devices")
                            .with(TenantTestAuthentication.memberOfTenant(tenantId))
                            .with(TenantTestAuthentication.withTenantHeader(tenantId))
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
                    .andReturn();
            UUID deviceId = UUID.fromString(objectMapper
                    .readTree(device.getResponse().getContentAsString())
                    .get("id")
                    .asText());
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
        }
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
package com.aquasense.payment;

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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentReceivablesAgingIntegrationTest extends PostgresIntegrationTest {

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
    private UUID customerId;
    private UUID connectionId;
    private String externalDeviceId;
    private UUID novemberPeriodId;
    private UUID decemberPeriodId;
    private UUID tariffPlanId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Recv", "TEN-RCV-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("recv-admin", "recv@example.com", "Recv Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        bootstrapBillingFixture();
    }

    @Test
    void summarizesOutstandingBalancesByAgingBucket() throws Exception {
        UUID overdueInvoiceId = issueInvoice(novemberPeriodId, "2026-11-01", "2026-11-20");
        UUID currentInvoiceId = issueInvoice(decemberPeriodId, "2026-12-01", "2026-12-31");

        BigDecimal overdueTotal = invoiceTotal(overdueInvoiceId);
        BigDecimal currentTotal = invoiceTotal(currentInvoiceId);
        BigDecimal partialPayment = new BigDecimal("5.00");
        BigDecimal overdueRemaining = overdueTotal.subtract(partialPayment);

        mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "amount": %s,
                                  "providerReference": "RCV-PARTIAL",
                                  "idempotencyKey": "idem-rcv-1",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "allocatedAmount": %s
                                    }
                                  ]
                                }
                                """,
                                customerId, partialPayment, overdueInvoiceId, partialPayment))
                        .with(csrf()))
                .andExpect(status().isCreated());

        MvcResult aging = mockMvc.perform(get("/api/v1/payments/receivables/aging")
                        .queryParam("asOfDate", "2026-12-16")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();

        var body = objectMapper.readTree(aging.getResponse().getContentAsString());
        assertThat(body.get("asOfDate").asText()).isEqualTo("2026-12-16");
        assertThat(body.get("openInvoiceCount").asInt()).isEqualTo(2);
        assertThat(body.get("totalOutstanding").decimalValue())
                .isEqualByComparingTo(overdueRemaining.add(currentTotal));
        assertThat(body.get("buckets").get("days1To30").decimalValue()).isEqualByComparingTo(overdueRemaining);
        assertThat(body.get("buckets").get("current").decimalValue()).isEqualByComparingTo(currentTotal);

        MvcResult customerOnly = mockMvc.perform(get("/api/v1/payments/receivables/aging")
                        .queryParam("customerId", customerId.toString())
                        .queryParam("asOfDate", "2026-12-16")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(customerOnly.getResponse().getContentAsString())
                        .get("totalOutstanding")
                        .decimalValue())
                .isEqualByComparingTo(overdueRemaining.add(currentTotal));

        assertThat(objectMapper
                        .readTree(mockMvc.perform(get("/api/v1/payments/receivables/aging")
                                        .queryParam("customerId", UUID.randomUUID().toString())
                                        .queryParam("asOfDate", "2026-12-16")
                                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString())
                        .get("totalOutstanding")
                        .decimalValue())
                .isEqualByComparingTo("0");

        mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "amount": %s,
                                  "providerReference": "RCV-PAYOFF",
                                  "idempotencyKey": "idem-rcv-2",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "allocatedAmount": %s
                                    }
                                  ]
                                }
                                """,
                                customerId, currentTotal, currentInvoiceId, currentTotal))
                        .with(csrf()))
                .andExpect(status().isCreated());

        MvcResult afterPay = mockMvc.perform(get("/api/v1/payments/receivables/aging")
                        .queryParam("asOfDate", "2026-12-16")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(afterPay.getResponse().getContentAsString())
                        .get("openInvoiceCount")
                        .asInt())
                .isEqualTo(1);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        MvcResult collections = mockMvc.perform(get("/api/v1/payments/collections/summary")
                        .queryParam("fromDate", today.toString())
                        .queryParam("toDate", today.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(collections.getResponse().getContentAsString())
                        .get("paymentCount")
                        .asLong())
                .isEqualTo(2);
        assertThat(objectMapper
                        .readTree(collections.getResponse().getContentAsString())
                        .get("totalCollected")
                        .decimalValue())
                .isEqualByComparingTo(partialPayment.add(currentTotal));
    }

    private java.math.BigDecimal invoiceTotal(UUID invoiceId) throws Exception {
        return objectMapper
                .readTree(mockMvc.perform(get("/api/v1/billing/invoices/{id}", invoiceId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("balanceDue")
                .decimalValue();
    }

    private UUID issueInvoice(UUID billingPeriodId, String issueDate, String dueDate) throws Exception {
        MvcResult issued = mockMvc.perform(post("/api/v1/billing/invoices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "tariffPlanId": "%s",
                                  "billingPeriodId": "%s",
                                  "serviceConnectionId": "%s",
                                  "issueDate": "%s",
                                  "dueDate": "%s"
                                }
                                """,
                                tariffPlanId, billingPeriodId, connectionId, issueDate, dueDate))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(issued.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    private void bootstrapBillingFixture() throws Exception {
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
        UUID orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());

        customerId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/customers")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "customerNumber": "CUS-RCV",
                                          "customerType": "INDIVIDUAL",
                                          "fullName": "Recv Customer"
                                        }
                                        """)
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());

        UUID accountId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(get("/api/v1/customers/{id}/accounts", customerId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get(0)
                .get("id")
                .asText());

        connectionId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/service-connections")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "customerId": "%s",
                                          "accountId": "%s",
                                          "organizationUnitId": "%s",
                                          "connectionNumber": "SC-RCV",
                                          "serviceType": "POTABLE_WATER"
                                        }
                                        """,
                                        customerId, accountId, orgUnitId))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());

        externalDeviceId = "mqtt/recv/device-1";
        UUID deviceId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/devices")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "deviceModelId": "%s",
                                          "serialNumber": "SN-RCV",
                                          "externalDeviceId": "%s"
                                        }
                                        """,
                                        SEED_MODEL_ID, externalDeviceId))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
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

        ingest("rcv-1", 1, Instant.parse("2026-11-01T10:00:00Z"));
        ingest("rcv-2", 5, Instant.parse("2026-11-12T10:00:00Z"));

        novemberPeriodId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/billing-periods")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "name": "November 2026",
                                          "startDate": "2026-11-01",
                                          "endDate": "2026-11-30"
                                        }
                                        """)
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());

        decemberPeriodId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/billing-periods")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "name": "December 2026",
                                          "startDate": "2026-12-01",
                                          "endDate": "2026-12-31"
                                        }
                                        """)
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());

        ingest("rcv-dec-1", 5, Instant.parse("2026-12-05T10:00:00Z"));
        ingest("rcv-dec-2", 9, Instant.parse("2026-12-12T10:00:00Z"));

        tariffPlanId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/tariff-plans")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "name": "Flat",
                                          "code": "FLAT-RCV",
                                          "effectiveFrom": "2026-01-01T00:00:00Z",
                                          "unitPrice": 5.00,
                                          "fixedCharge": 2.00
                                        }
                                        """)
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("plan")
                .get("id")
                .asText());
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
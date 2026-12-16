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
class PaymentRefundIntegrationTest extends PostgresIntegrationTest {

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
    private UUID billingPeriodId;
    private UUID tariffPlanId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Refund", "TEN-RFD-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("refund-admin", "refund@example.com", "Refund Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        bootstrapFixture();
    }

    @Test
    void refundReversesAllocationAndUpdatesInvoicePaidAmount() throws Exception {
        UUID invoiceId = issueInvoice();
        String total = objectMapper
                .readTree(mockMvc.perform(get("/api/v1/billing/invoices/{id}", invoiceId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("totalAmount")
                .asText();

        MvcResult payment = mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "amount": %s,
                                  "providerReference": "RCPT-RFD-1",
                                  "idempotencyKey": "idem-rfd-pay",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "allocatedAmount": %s
                                    }
                                  ]
                                }
                                """,
                                customerId, total, invoiceId, total))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID paymentId = UUID.fromString(objectMapper
                .readTree(payment.getResponse().getContentAsString())
                .get("id")
                .asText());

        mockMvc.perform(post("/api/v1/payments/{id}/refunds", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "amount": %s,
                                  "reason": "Customer dispute",
                                  "idempotencyKey": "idem-rfd-1",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "reversedAmount": %s
                                    }
                                  ]
                                }
                                """,
                                total, invoiceId, total))
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult invoiceAfter = mockMvc.perform(get("/api/v1/billing/invoices/{id}", invoiceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(invoiceAfter.getResponse().getContentAsString())
                        .get("paidAmount")
                        .decimalValue())
                .isEqualByComparingTo("0.00");
        assertThat(objectMapper
                        .readTree(invoiceAfter.getResponse().getContentAsString())
                        .get("balanceDue")
                        .decimalValue())
                .isEqualByComparingTo(total);

        MvcResult paymentAfter = mockMvc.perform(get("/api/v1/payments/{id}", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(paymentAfter.getResponse().getContentAsString())
                        .get("status")
                        .asText())
                .isEqualTo("REFUNDED");
        assertThat(objectMapper
                        .readTree(paymentAfter.getResponse().getContentAsString())
                        .get("refundedAmount")
                        .decimalValue())
                .isEqualByComparingTo(total);
    }

    @Test
    void pendingRefundRequiresSeparateApproverBeforeInvoiceReversal() throws Exception {
        UUID approvalTenant = tenantManagementService
                .create("Rfd Appr", "TEN-RFDAP-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        String maker = "rfd-maker";
        String checker = "rfd-checker";
        var makerUser = userIdentityService.findOrCreate(maker, "maker-rfd@example.com", "Refund Maker");
        var checkerUser = userIdentityService.findOrCreate(checker, "checker-rfd@example.com", "Refund Checker");
        tenantMembershipService.grantMembership(approvalTenant, makerUser.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(
                approvalTenant, checkerUser.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenantAs(approvalTenant, maker))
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

        tenantId = approvalTenant;
        bootstrapFixture();
        UUID localInvoiceId = issueInvoice();

        String total = objectMapper
                .readTree(mockMvc.perform(get("/api/v1/billing/invoices/{id}", localInvoiceId)
                                .with(TenantTestAuthentication.memberOfTenantAs(approvalTenant, maker))
                                .with(TenantTestAuthentication.withTenantHeader(approvalTenant)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("totalAmount")
                .asText();

        MvcResult payment = mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenantAs(approvalTenant, maker))
                        .with(TenantTestAuthentication.withTenantHeader(approvalTenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "amount": %s,
                                  "providerReference": "RCPT-RFD-AP",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "allocatedAmount": %s
                                    }
                                  ]
                                }
                                """,
                                customerId, total, localInvoiceId, total))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID localPaymentId = UUID.fromString(objectMapper
                .readTree(payment.getResponse().getContentAsString())
                .get("id")
                .asText());

        MvcResult requested = mockMvc.perform(post("/api/v1/payments/{id}/refunds", localPaymentId)
                        .with(TenantTestAuthentication.memberOfTenantAs(approvalTenant, maker))
                        .with(TenantTestAuthentication.withTenantHeader(approvalTenant))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "amount": %s,
                                  "reason": "Awaiting approval",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "reversedAmount": %s
                                    }
                                  ]
                                }
                                """,
                                total, localInvoiceId, total))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();

        UUID refundId = UUID.fromString(objectMapper
                .readTree(requested.getResponse().getContentAsString())
                .get("refunds")
                .get(0)
                .get("id")
                .asText());
        assertThat(objectMapper
                        .readTree(requested.getResponse().getContentAsString())
                        .get("refunds")
                        .get(0)
                        .get("status")
                        .asText())
                .isEqualTo("PENDING");

        assertThat(objectMapper
                        .readTree(mockMvc.perform(get("/api/v1/billing/invoices/{id}", localInvoiceId)
                                        .with(TenantTestAuthentication.memberOfTenantAs(approvalTenant, checker))
                                        .with(TenantTestAuthentication.withTenantHeader(approvalTenant)))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString())
                        .get("paidAmount")
                        .decimalValue())
                .isEqualByComparingTo(total);

        mockMvc.perform(post(
                                "/api/v1/payments/{paymentId}/refunds/{refundId}/approve",
                                localPaymentId,
                                refundId)
                        .with(TenantTestAuthentication.memberOfTenantAs(approvalTenant, maker))
                        .with(TenantTestAuthentication.withTenantHeader(approvalTenant))
                        .with(csrf()))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post(
                                "/api/v1/payments/{paymentId}/refunds/{refundId}/approve",
                                localPaymentId,
                                refundId)
                        .with(TenantTestAuthentication.memberOfTenantAs(approvalTenant, checker))
                        .with(TenantTestAuthentication.withTenantHeader(approvalTenant))
                        .with(csrf()))
                .andExpect(status().isOk());

        assertThat(objectMapper
                        .readTree(mockMvc.perform(get("/api/v1/billing/invoices/{id}", localInvoiceId)
                                        .with(TenantTestAuthentication.memberOfTenantAs(approvalTenant, checker))
                                        .with(TenantTestAuthentication.withTenantHeader(approvalTenant)))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString())
                        .get("paidAmount")
                        .decimalValue())
                .isEqualByComparingTo("0.00");
    }

    @Test
    void refundsUnappliedBalanceWithoutAllocationReversals() throws Exception {
        UUID invoiceId = issueInvoice();
        String total = objectMapper
                .readTree(mockMvc.perform(get("/api/v1/billing/invoices/{id}", invoiceId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("totalAmount")
                .asText();

        MvcResult payment = mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "amount": 30.00,
                                  "providerReference": "RCPT-RFD-2",
                                  "idempotencyKey": "idem-rfd-pay-2",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "allocatedAmount": %s
                                    }
                                  ]
                                }
                                """,
                                customerId, invoiceId, total))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID paymentId = UUID.fromString(objectMapper
                .readTree(payment.getResponse().getContentAsString())
                .get("id")
                .asText());

        mockMvc.perform(post("/api/v1/payments/{id}/refunds", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 5.00,
                                  "reason": "Unapplied correction",
                                  "allocations": []
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult paymentAfter = mockMvc.perform(get("/api/v1/payments/{id}", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(paymentAfter.getResponse().getContentAsString())
                        .get("status")
                        .asText())
                .isEqualTo("PARTIALLY_REFUNDED");
        BigDecimal unappliedAfter = objectMapper
                .readTree(paymentAfter.getResponse().getContentAsString())
                .get("unappliedAmount")
                .decimalValue();
        assertThat(unappliedAfter).isEqualByComparingTo("8.00");
    }

    private UUID issueInvoice() throws Exception {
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

    private void bootstrapFixture() throws Exception {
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
                                          "customerNumber": "CUS-RFD",
                                          "customerType": "INDIVIDUAL",
                                          "fullName": "Refund Customer"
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
                                          "connectionNumber": "SC-RFD",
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

        externalDeviceId = "mqtt/rfd/device-1";
        UUID deviceId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/devices")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "deviceModelId": "%s",
                                          "serialNumber": "SN-RFD",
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

        ingest("rfd-1", 1, Instant.parse("2026-11-01T10:00:00Z"));
        ingest("rfd-2", 4, Instant.parse("2026-11-12T10:00:00Z"));

        billingPeriodId = UUID.fromString(objectMapper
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

        tariffPlanId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/tariff-plans")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "name": "Flat",
                                          "code": "FLAT-RFD",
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
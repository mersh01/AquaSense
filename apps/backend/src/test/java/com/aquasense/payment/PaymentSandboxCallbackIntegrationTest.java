package com.aquasense.payment;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.payment.api.PaymentSandboxCallbackAuthFilter;
import com.aquasense.payment.application.PaymentSandboxCallbackSignatureService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.shared.tenant.TenantContextFilter;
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

import java.nio.charset.StandardCharsets;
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
class PaymentSandboxCallbackIntegrationTest extends PostgresIntegrationTest {

    static final UUID SEED_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final String CALLBACK_SECRET = "sandbox-secret-min16";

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
                .create("Sandbox Pay", "TEN-SBX-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("sbx-admin", "sbx@example.com", "Sandbox Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "settings": {
                                    "general": {
                                      "paymentSandboxCallbackSecret": "%s"
                                    }
                                  }
                                }
                                """
                                        .formatted(CALLBACK_SECRET)))
                .andExpect(status().isOk());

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

        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-SBX",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Sandbox Customer"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        customerId = UUID.fromString(objectMapper
                .readTree(customer.getResponse().getContentAsString())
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
                                          "connectionNumber": "SC-SBX",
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

        externalDeviceId = "mqtt/sbx/device-1";
        UUID deviceId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/devices")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "deviceModelId": "%s",
                                          "serialNumber": "SN-SBX",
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

        ingest("sbx-1", 1, Instant.parse("2026-11-01T10:00:00Z"));
        ingest("sbx-2", 6, Instant.parse("2026-11-12T10:00:00Z"));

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
                                          "code": "FLAT-SBX",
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

    @Test
    void signedSandboxCallbackRecordsPaymentAndDuplicateReturnsOk() throws Exception {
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

        UUID invoiceId = UUID.fromString(objectMapper
                .readTree(issued.getResponse().getContentAsString())
                .get("id")
                .asText());
        String partial = "5.00";

        String body = String.format(
                """
                {
                  "customerId": "%s",
                  "amount": %s,
                  "currencyCode": "ETB",
                  "providerReference": "SBX-REF-1001",
                  "providerTransactionId": "SBX-TX-1001",
                  "allocations": [
                    {
                      "invoiceId": "%s",
                      "allocatedAmount": %s
                    }
                  ]
                }
                """,
                customerId, partial, invoiceId, partial);
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        String signature = PaymentSandboxCallbackSignatureService.sign(CALLBACK_SECRET, bodyBytes);

        MvcResult created = mockMvc.perform(post(PaymentSandboxCallbackAuthFilter.SANDBOX_CALLBACK_PATH)
                        .header(TenantContextFilter.TENANT_HEADER, tenantId.toString())
                        .header(PaymentSandboxCallbackSignatureService.SIGNATURE_HEADER, signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyBytes))
                .andExpect(status().isCreated())
                .andReturn();

        assertThat(objectMapper
                        .readTree(created.getResponse().getContentAsString())
                        .get("provider")
                        .asText())
                .isEqualTo("SANDBOX");

        mockMvc.perform(post(PaymentSandboxCallbackAuthFilter.SANDBOX_CALLBACK_PATH)
                        .header(TenantContextFilter.TENANT_HEADER, tenantId.toString())
                        .header(PaymentSandboxCallbackSignatureService.SIGNATURE_HEADER, signature)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyBytes))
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
                .isEqualByComparingTo(partial);
    }

    @Test
    void invalidSignatureIsRejected() throws Exception {
        byte[] body = "{\"customerId\":\"00000000-0000-0000-0000-000000000001\"}"
                .getBytes(StandardCharsets.UTF_8);
        mockMvc.perform(post(PaymentSandboxCallbackAuthFilter.SANDBOX_CALLBACK_PATH)
                        .header(TenantContextFilter.TENANT_HEADER, tenantId.toString())
                        .header(PaymentSandboxCallbackSignatureService.SIGNATURE_HEADER, "sha256=deadbeef")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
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
package com.aquasense.billing;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BillingInvoiceAdjustmentApprovalIntegrationTest extends PostgresIntegrationTest {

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
    private UUID invoiceId;
    private String makerPrincipal = "adj-maker";
    private String checkerPrincipal = "adj-checker";

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Adj Appr", "TEN-ADJAP-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var maker = userIdentityService.findOrCreate(makerPrincipal, "adj-maker@example.com", "Adj Maker");
        var checker = userIdentityService.findOrCreate(checkerPrincipal, "adj-checker@example.com", "Adj Checker");
        tenantMembershipService.grantMembership(tenantId, maker.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(tenantId, checker.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "settings": {
                                    "general": {
                                      "billingAdjustmentsRequireApproval": true
                                    }
                                  }
                                }
                                """))
                .andExpect(status().isOk());

        invoiceId = issueInvoiceWithConsumption();
    }

    @Test
    void pendingAdjustmentDoesNotAffectBalanceUntilApproved() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/billing/invoices/{id}/adjustments", invoiceId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "adjustmentType": "CREDIT",
                                  "amount": 2.00,
                                  "reason": "Awaiting approval"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID adjustmentId = UUID.fromString(objectMapper
                .readTree(created.getResponse().getContentAsString())
                .get("id")
                .asText());
        assertThat(objectMapper
                        .readTree(created.getResponse().getContentAsString())
                        .get("status")
                        .asText())
                .isEqualTo("PENDING");

        MvcResult beforeApprove = mockMvc.perform(get("/api/v1/billing/invoices/{id}", invoiceId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, checkerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(beforeApprove.getResponse().getContentAsString())
                        .get("balanceDue")
                        .decimalValue())
                .isEqualByComparingTo("10.00");

        mockMvc.perform(post(
                                "/api/v1/billing/invoices/{invoiceId}/adjustments/{adjustmentId}/approve",
                                invoiceId,
                                adjustmentId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post(
                                "/api/v1/billing/invoices/{invoiceId}/adjustments/{adjustmentId}/approve",
                                invoiceId,
                                adjustmentId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, checkerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk());

        MvcResult afterApprove = mockMvc.perform(get("/api/v1/billing/invoices/{id}", invoiceId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, checkerPrincipal))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper
                        .readTree(afterApprove.getResponse().getContentAsString())
                        .get("balanceDue")
                        .decimalValue())
                .isEqualByComparingTo("8.00");
    }

    private UUID issueInvoiceWithConsumption() throws Exception {
        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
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

        UUID customerId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/customers")
                                .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "customerNumber": "CUS-APPR",
                                          "customerType": "INDIVIDUAL",
                                          "fullName": "Approval Customer"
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
                                .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get(0)
                .get("id")
                .asText());

        UUID connectionId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/service-connections")
                                .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "customerId": "%s",
                                          "accountId": "%s",
                                          "organizationUnitId": "%s",
                                          "connectionNumber": "SC-APPR",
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

        String externalDeviceId = "mqtt/appr/device-1";
        UUID deviceId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/devices")
                                .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "deviceModelId": "%s",
                                          "serialNumber": "SN-APPR",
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
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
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

        ingest(externalDeviceId, "appr-1", 1, Instant.parse("2026-11-01T10:00:00Z"));
        ingest(externalDeviceId, "appr-2", 4, Instant.parse("2026-11-12T10:00:00Z"));

        UUID billingPeriodId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/billing-periods")
                                .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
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

        UUID tariffPlanId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/tariff-plans")
                                .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "name": "Flat",
                                          "code": "FLAT-APPR",
                                          "effectiveFrom": "2026-01-01T00:00:00Z",
                                          "unitPrice": 3.00,
                                          "fixedCharge": 1.00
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

        MvcResult issued = mockMvc.perform(post("/api/v1/billing/invoices")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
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

    private void ingest(String externalDeviceId, String messageId, double value, Instant measuredAt)
            throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, makerPrincipal))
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
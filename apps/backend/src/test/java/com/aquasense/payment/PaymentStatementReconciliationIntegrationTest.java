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
class PaymentStatementReconciliationIntegrationTest extends PostgresIntegrationTest {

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
    private UUID paymentId;
    private String paymentAmount;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Recon", "TEN-RCN-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("recon-admin", "recon@example.com", "Recon Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        customerId = bootstrapCustomer();
        paymentId = recordManualPayment("STMT-MATCH-1", "15.00");
        paymentAmount = "15.00";
    }

    @Test
    void matchesStatementLinesAndDetectsDiscrepancies() throws Exception {
        MvcResult imported = mockMvc.perform(post("/api/v1/payments/reconciliation/statements")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "provider": "MANUAL",
                                  "statementReference": "STMT-2026-08",
                                  "periodFrom": "2026-08-01",
                                  "periodTo": "2026-08-31",
                                  "lines": [
                                    {
                                      "providerReference": "STMT-MATCH-1",
                                      "amount": %s,
                                      "transactionAt": "2026-08-15T12:00:00Z"
                                    },
                                    {
                                      "providerReference": "STMT-UNKNOWN",
                                      "amount": 5.00,
                                      "transactionAt": "2026-08-16T12:00:00Z"
                                    },
                                    {
                                      "providerReference": "STMT-MISMATCH",
                                      "amount": 9.99,
                                      "transactionAt": "2026-08-17T12:00:00Z"
                                    }
                                  ]
                                }
                                """,
                                paymentAmount))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID batchId = UUID.fromString(objectMapper
                .readTree(imported.getResponse().getContentAsString())
                .get("id")
                .asText());

        recordManualPayment("STMT-MISMATCH", "10.00");

        MvcResult processed = mockMvc.perform(post("/api/v1/payments/reconciliation/batches/{id}/match", batchId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();

        var body = objectMapper.readTree(processed.getResponse().getContentAsString());
        assertThat(body.get("matchedCount").asInt()).isEqualTo(1);
        assertThat(body.get("discrepancyCount").asInt()).isEqualTo(2);
        assertThat(body.get("status").asText()).isEqualTo("PROCESSED");

        mockMvc.perform(post("/api/v1/payments/{id}/reconcile", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reconciliationReference": "STMT-2026-08",
                                  "notes": "Matched to August provider statement"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsCrossTenantBatchAccess() throws Exception {
        UUID otherTenant = tenantManagementService
                .create("Other", "TEN-OTH-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var otherAdmin = userIdentityService.findOrCreate("other-admin", "other@example.com", "Other");
        tenantMembershipService.grantMembership(otherTenant, otherAdmin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult imported = mockMvc.perform(post("/api/v1/payments/reconciliation/statements")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provider": "MANUAL",
                                  "statementReference": "STMT-ISO",
                                  "periodFrom": "2026-08-01",
                                  "periodTo": "2026-08-31",
                                  "lines": [
                                    {
                                      "providerReference": "STMT-MATCH-1",
                                      "amount": 15.00,
                                      "transactionAt": "2026-08-15T12:00:00Z"
                                    }
                                  ]
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID batchId = UUID.fromString(objectMapper
                .readTree(imported.getResponse().getContentAsString())
                .get("id")
                .asText());

        mockMvc.perform(get("/api/v1/payments/reconciliation/batches/{id}", batchId)
                        .with(TenantTestAuthentication.memberOfTenant(otherTenant))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenant)))
                .andExpect(status().isNotFound());
    }

    private UUID recordManualPayment(String providerReference, String amount) throws Exception {
        MvcResult payment = mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "amount": %s,
                                  "providerReference": "%s",
                                  "receivedAt": "2026-08-15T10:00:00Z",
                                  "allocations": []
                                }
                                """,
                                customerId, amount, providerReference))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(payment.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    private UUID bootstrapCustomer() throws Exception {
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

        UUID createdCustomerId = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/customers")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "customerNumber": "CUS-RCN",
                                          "customerType": "INDIVIDUAL",
                                          "fullName": "Recon Customer"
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
                .readTree(mockMvc.perform(get("/api/v1/customers/{id}/accounts", createdCustomerId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get(0)
                .get("id")
                .asText());

        mockMvc.perform(post("/api/v1/service-connections")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "accountId": "%s",
                                  "organizationUnitId": "%s",
                                  "connectionNumber": "SC-RCN",
                                  "serviceType": "POTABLE_WATER"
                                }
                                """,
                                createdCustomerId, accountId, orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated());
        return createdCustomerId;
    }
}
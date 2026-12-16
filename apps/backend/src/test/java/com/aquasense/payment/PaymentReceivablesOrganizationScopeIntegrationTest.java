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
class PaymentReceivablesOrganizationScopeIntegrationTest extends PostgresIntegrationTest {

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
    private UUID orgUnitA;
    private UUID orgUnitB;
    private UUID customerA;
    private UUID customerB;
    private UUID connectionA;
    private UUID connectionB;
    private UUID billingPeriodId;
    private UUID tariffPlanId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Org Recv", "TEN-ORC-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("orgrecv-admin", "orgrecv@example.com", "Org Recv Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        bootstrapOrganizationAndConnections();
    }

    @Test
    void agingFilteredByOrganizationSubtree() throws Exception {
        issueInvoice(connectionA);
        UUID invoiceB = issueInvoice(connectionB);
        String totalB = invoiceTotal(invoiceB);

        MvcResult scoped = mockMvc.perform(get("/api/v1/payments/receivables/aging")
                        .queryParam("organizationUnitId", orgUnitB.toString())
                        .queryParam("asOfDate", "2026-12-20")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(objectMapper
                        .readTree(scoped.getResponse().getContentAsString())
                        .get("totalOutstanding")
                        .decimalValue())
                .isEqualByComparingTo(totalB);
        assertThat(objectMapper
                        .readTree(scoped.getResponse().getContentAsString())
                        .get("organizationUnitId")
                        .asText())
                .isEqualTo(orgUnitB.toString());
    }

    private void bootstrapOrganizationAndConnections() throws Exception {
        MvcResult regionLevel = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Region","code":"REGION","depth":1,"allowedParentLevelIds":[]}
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID regionLevelId = UUID.fromString(objectMapper
                .readTree(regionLevel.getResponse().getContentAsString())
                .get("id")
                .asText());

        MvcResult zoneLevel = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"name":"Zone","code":"ZONE","depth":2,"allowedParentLevelIds":["%s"]}
                                """,
                                regionLevelId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID zoneLevelId = UUID.fromString(objectMapper
                .readTree(zoneLevel.getResponse().getContentAsString())
                .get("id")
                .asText());

        orgUnitA = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/organization-units")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {"name":"Region A","code":"R-A","levelId":"%s","status":"ACTIVE"}
                                        """,
                                        regionLevelId))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());

        orgUnitB = UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/organization-units")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {"name":"Zone B","code":"Z-B","levelId":"%s","status":"ACTIVE","parentId":"%s"}
                                        """,
                                        zoneLevelId, orgUnitA))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());

        customerA = createCustomer("CUS-ORC-A");
        customerB = createCustomer("CUS-ORC-B");
        connectionA = createConnection(customerA, orgUnitA, "SC-ORC-A");
        connectionB = createConnection(customerB, orgUnitB, "SC-ORC-B");

        UUID deviceId = registerDevice("mqtt/orc/device-a");
        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceId":"%s","serviceConnectionId":"%s"}
                                """,
                                deviceId, connectionA))
                        .with(csrf()))
                .andExpect(status().isCreated());

        UUID deviceB = registerDevice("mqtt/orc/device-b");
        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceId":"%s","serviceConnectionId":"%s"}
                                """,
                                deviceB, connectionB))
                        .with(csrf()))
                .andExpect(status().isCreated());

        ingest("mqtt/orc/device-a", "orc-a-1", 3, Instant.parse("2026-11-12T10:00:00Z"));
        ingest("mqtt/orc/device-b", "orc-b-1", 4, Instant.parse("2026-11-12T10:00:00Z"));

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
                                          "name": "Flat Orc",
                                          "code": "FLAT-ORC",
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

    private UUID createCustomer(String number) throws Exception {
        return UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/customers")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "customerNumber": "%s",
                                          "customerType": "INDIVIDUAL",
                                          "fullName": "Customer %s"
                                        }
                                        """,
                                        number, number))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());
    }

    private UUID createConnection(UUID customerId, UUID organizationUnitId, String connectionNumber) throws Exception {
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
        return UUID.fromString(objectMapper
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
                                          "connectionNumber": "%s",
                                          "serviceType": "POTABLE_WATER"
                                        }
                                        """,
                                        customerId, accountId, organizationUnitId, connectionNumber))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());
    }

    private UUID registerDevice(String externalDeviceId) throws Exception {
        return UUID.fromString(objectMapper
                .readTree(mockMvc.perform(post("/api/v1/devices")
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(String.format(
                                        """
                                        {
                                          "deviceModelId": "%s",
                                          "serialNumber": "SN-%s",
                                          "externalDeviceId": "%s"
                                        }
                                        """,
                                        SEED_MODEL_ID, UUID.randomUUID().toString().substring(0, 6), externalDeviceId))
                                .with(csrf()))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asText());
    }

    private void ingest(String externalDeviceId, String messageId, double value, Instant measuredAt) throws Exception {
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

    private UUID issueInvoice(UUID connectionId) throws Exception {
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

    private String invoiceTotal(UUID invoiceId) throws Exception {
        return objectMapper
                .readTree(mockMvc.perform(get("/api/v1/billing/invoices/{id}", invoiceId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("totalAmount")
                .asText();
    }
}
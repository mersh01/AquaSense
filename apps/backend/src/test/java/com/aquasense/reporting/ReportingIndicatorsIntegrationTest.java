package com.aquasense.reporting;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.JsonNode;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportingIndicatorsIntegrationTest extends PostgresIntegrationTest {

    private static final UUID SEED_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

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
    private UUID otherTenantId;
    private UUID zoneAId;
    private UUID zoneBId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Reporting Tenant", "TEN-REP-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        otherTenantId = tenantManagementService
                .create("Other Reporting Tenant", "TEN-REPB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var admin = userIdentityService.findOrCreate("rep-admin", "rep@example.com", "Reporting Admin");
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

        zoneAId = createUnit(levelId, "Zone A", "Z-A");
        zoneBId = createUnit(levelId, "Zone B", "Z-B");

        UUID cusA = createCustomer("CUS-REP-A", "Customer A");
        UUID scA = createConnection(cusA, getDefaultAccountId(cusA), zoneAId, "SC-REP-A");

        UUID cusB = createCustomer("CUS-REP-B", "Customer B");
        UUID scB = createConnection(cusB, getDefaultAccountId(cusB), zoneBId, "SC-REP-B");

        String extA = "DEV-REP-A-" + UUID.randomUUID().toString().substring(0, 6);
        String extB = "DEV-REP-B-" + UUID.randomUUID().toString().substring(0, 6);
        UUID devA = registerDevice("SN-REP-A", extA);
        UUID devB = registerDevice("SN-REP-B", extB);
        installDevice(devA, scA);
        installDevice(devB, scB);

        ingest(extA, "rep-a-1", 10, Instant.parse("2026-06-01T10:00:00Z"));
        ingest(extA, "rep-a-2", 20, Instant.parse("2026-06-20T10:00:00Z"));
        ingest(extB, "rep-b-1", 30, Instant.parse("2026-06-01T10:00:00Z"));
        ingest(extB, "rep-b-2", 50, Instant.parse("2026-06-20T10:00:00Z"));

        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"June 2026","startDate":"2026-06-01","endDate":"2026-06-30"}
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID periodId = UUID.fromString(
                objectMapper.readTree(period.getResponse().getContentAsString()).get("id").asText());

        MvcResult tariff = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Flat","code":"FLAT","effectiveFrom":"2026-01-01T00:00:00Z","unitPrice":10.00,"fixedCharge":5.00}
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID tariffId = UUID.fromString(objectMapper
                .readTree(tariff.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());

        UUID invA = issueInvoice(tariffId, periodId, scA);
        issueInvoice(tariffId, periodId, scB);

        // Pay invoice A (10*10 + 5 = 105.00)
        mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerId": "%s",
                                  "amount": 105.00,
                                  "currencyCode": "ETB",
                                  "providerReference": "REF-REP-1",
                                  "allocations": [{"invoiceId": "%s", "allocatedAmount": 105.00}]
                                }
                                """,
                                cusA, invA))
                        .with(csrf()))
                .andExpect(status().isCreated());

        // Raise one open alert in Zone A
        mockMvc.perform(post("/api/v1/alerts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"organizationUnitId":"%s","alertType":"OPERATIONAL","severity":"HIGH","title":"Pump pressure drop"}
                                """,
                                zoneAId))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    @Test
    void indicatorsReconcileTenantWideAndByOrganizationScope() throws Exception {
        MvcResult tenantRes = mockMvc.perform(get("/api/v1/reports/indicators")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode tenantJson = objectMapper.readTree(tenantRes.getResponse().getContentAsString());
        assertThat(tenantJson.get("totalCustomers").asLong()).isEqualTo(2L);
        assertThat(tenantJson.get("totalConnections").asLong()).isEqualTo(2L);
        assertThat(tenantJson.get("installedMeters").asLong()).isEqualTo(2L);
        assertThat(new BigDecimal(tenantJson.get("billedConsumption").asText())).isEqualByComparingTo("30");
        assertThat(tenantJson.get("issuedInvoiceCount").asLong()).isEqualTo(2L);
        // Zone A: 105.00, Zone B: 20*10+5 = 205.00 => total 310.00, paid 105.00, outstanding 205.00
        assertThat(new BigDecimal(tenantJson.get("totalBilledAmount").asText())).isEqualByComparingTo("310.00");
        assertThat(new BigDecimal(tenantJson.get("totalPaidAmount").asText())).isEqualByComparingTo("105.00");
        assertThat(new BigDecimal(tenantJson.get("outstandingBilledAmount").asText()))
                .isEqualByComparingTo("205.00");
        assertThat(tenantJson.get("openAlertCount").asLong()).isEqualTo(1L);
        assertThat(tenantJson.get("coverageScope").asText()).isEqualTo("TENANT");
        assertThat(tenantJson.get("consumptionUnit").asText()).isEqualTo("m3");
        assertThat(tenantJson.get("currencyCode").asText()).isEqualTo("ETB");
        assertThat(tenantJson.get("metricDefinitions").isArray()).isTrue();
        assertThat(tenantJson.get("metricDefinitions")).hasSizeGreaterThan(5);

        mockMvc.perform(get("/api/v1/reports/metric-definitions")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk());

        // Scoped to Zone A
        MvcResult zoneARes = mockMvc.perform(get("/api/v1/reports/indicators")
                        .param("organizationUnitId", zoneAId.toString())
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode zoneAJson = objectMapper.readTree(zoneARes.getResponse().getContentAsString());
        assertThat(zoneAJson.get("totalCustomers").asLong()).isEqualTo(1L);
        assertThat(zoneAJson.get("totalConnections").asLong()).isEqualTo(1L);
        assertThat(zoneAJson.get("installedMeters").asLong()).isEqualTo(1L);
        assertThat(new BigDecimal(zoneAJson.get("billedConsumption").asText())).isEqualByComparingTo("10");
        assertThat(new BigDecimal(zoneAJson.get("totalBilledAmount").asText())).isEqualByComparingTo("105.00");
        assertThat(new BigDecimal(zoneAJson.get("outstandingBilledAmount").asText()))
                .isEqualByComparingTo("0.00");
        assertThat(zoneAJson.get("openAlertCount").asLong()).isEqualTo(1L);
        assertThat(zoneAJson.get("coverageScope").asText()).isEqualTo("ORGANIZATION_SUBTREE");

        // Cross-tenant access denied
        mockMvc.perform(get("/api/v1/reports/indicators")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isForbidden());
    }

    private UUID createUnit(UUID levelId, String name, String code) throws Exception {
        MvcResult unit = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"name":"%s","code":"%s","levelId":"%s","status":"ACTIVE"}
                                """,
                                name, code, levelId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createCustomer(String customerNumber, String fullName) throws Exception {
        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"customerNumber":"%s","customerType":"INDIVIDUAL","fullName":"%s"}
                                """,
                                customerNumber, fullName))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(customer.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID getDefaultAccountId(UUID customerId) throws Exception {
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

    private UUID createConnection(UUID customerId, UUID accountId, UUID orgUnitId, String connectionNumber)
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
                                customerId, accountId, orgUnitId, connectionNumber))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(connection.getResponse().getContentAsString())
                .get("id")
                .asText());
    }

    private UUID registerDevice(String serial, String externalDeviceId) throws Exception {
        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceModelId":"%s","serialNumber":"%s","externalDeviceId":"%s"}
                                """,
                                SEED_MODEL_ID, serial, externalDeviceId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(device.getResponse().getContentAsString()).get("id").asText());
    }

    private void installDevice(UUID deviceId, UUID connectionId) throws Exception {
        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"deviceId":"%s","serviceConnectionId":"%s"}
                                """,
                                deviceId, connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    private void ingest(String externalDeviceId, String messageId, double readingValue, Instant measuredAt)
            throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "%s",
                                  "measuredAt": "%s",
                                  "readingValue": %s,
                                  "readingUnit": "m3"
                                }
                                """,
                                externalDeviceId, messageId, measuredAt, readingValue))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    private UUID issueInvoice(UUID tariffPlanId, UUID billingPeriodId, UUID connectionId) throws Exception {
        MvcResult issued = mockMvc.perform(post("/api/v1/billing/invoices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"tariffPlanId":"%s","billingPeriodId":"%s","serviceConnectionId":"%s"}
                                """,
                                tariffPlanId, billingPeriodId, connectionId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(issued.getResponse().getContentAsString()).get("id").asText());
    }
}

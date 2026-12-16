package com.aquasense.portal;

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
class CustomerPortalIntegrationTest extends PostgresIntegrationTest {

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
    private UUID customerAId;
    private UUID connectionAId;
    private UUID connectionBId;
    private UUID invoiceAId;
    private UUID invoiceBId;
    private String portalUserA;
    private String unlinkedUser;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Portal Self Tenant", "TEN-PSA-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        otherTenantId = tenantManagementService
                .create("Other Portal Tenant", "TEN-PSB-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var admin = userIdentityService.findOrCreate("psa-admin", "psa@example.com", "PSA Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        var userA = userIdentityService.findOrCreate("portal-user-a", "usera@example.com", "Portal User A");
        portalUserA = "portal-user-a";
        tenantMembershipService.grantMembership(tenantId, userA.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        var userUnlinked = userIdentityService.findOrCreate("portal-unlinked", "unlinked@example.com", "Unlinked User");
        unlinkedUser = "portal-unlinked";
        tenantMembershipService.grantMembership(tenantId, userUnlinked.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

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

        customerAId = createCustomer("CUS-POR-A", "Customer A");
        UUID customerAAccountId = getDefaultAccountId(customerAId);
        connectionAId = createConnection(customerAId, customerAAccountId, orgUnitId, "SC-POR-A");

        UUID customerBId = createCustomer("CUS-POR-B", "Customer B");
        UUID customerBAccountId = getDefaultAccountId(customerBId);
        connectionBId = createConnection(customerBId, customerBAccountId, orgUnitId, "SC-POR-B");

        mockMvc.perform(post("/api/v1/customers/{id}/user-links", customerAId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"userId\": \"%s\"}", userA.getId()))
                        .with(csrf()))
                .andExpect(status().isCreated());

        String extA = "DEV-POR-A-" + UUID.randomUUID().toString().substring(0, 6);
        String extB = "DEV-POR-B-" + UUID.randomUUID().toString().substring(0, 6);
        UUID deviceAId = registerDevice("SN-POR-A", extA);
        UUID deviceBId = registerDevice("SN-POR-B", extB);
        installDevice(deviceAId, connectionAId);
        installDevice(deviceBId, connectionBId);

        ingest(extA, "por-a-1", 10, Instant.parse("2026-06-01T10:00:00Z"));
        ingest(extA, "por-a-2", 25, Instant.parse("2026-06-20T10:00:00Z"));
        ingest(extB, "por-b-1", 100, Instant.parse("2026-06-01T10:00:00Z"));
        ingest(extB, "por-b-2", 120, Instant.parse("2026-06-20T10:00:00Z"));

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
        UUID billingPeriodId = UUID.fromString(
                objectMapper.readTree(period.getResponse().getContentAsString()).get("id").asText());

        MvcResult tariff = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Flat","code":"FLAT","effectiveFrom":"2026-01-01T00:00:00Z","unitPrice":10.00,"fixedCharge":2.00}
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID tariffPlanId = UUID.fromString(objectMapper
                .readTree(tariff.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());

        invoiceAId = issueInvoice(tariffPlanId, billingPeriodId, connectionAId);
        invoiceBId = issueInvoice(tariffPlanId, billingPeriodId, connectionBId);
    }

    @Test
    void customerViewsOwnAccountConsumptionAndInvoicesAndCannotAccessOthers() throws Exception {
        MvcResult accountResult = mockMvc.perform(get("/api/v1/me/portal/account")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode accountJson = objectMapper.readTree(accountResult.getResponse().getContentAsString());
        assertThat(accountJson.get("customer").get("id").asText()).isEqualTo(customerAId.toString());
        assertThat(accountJson.get("accounts")).hasSize(1);
        assertThat(accountJson.get("connections")).hasSize(1);
        assertThat(accountJson.get("connections").get(0).get("id").asText()).isEqualTo(connectionAId.toString());

        MvcResult consumptionResult = mockMvc.perform(get("/api/v1/me/portal/consumption")
                        .param("serviceConnectionId", connectionAId.toString())
                        .param("measuredFrom", "2026-06-01T00:00:00Z")
                        .param("measuredTo", "2026-06-30T23:59:59Z")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode consumptionJson = objectMapper.readTree(consumptionResult.getResponse().getContentAsString());
        assertThat(consumptionJson.get("hasActiveMeter").asBoolean()).isTrue();
        assertThat(new BigDecimal(consumptionJson.get("billableConsumption").asText()))
                .isEqualByComparingTo("15");

        MvcResult invoicesResult = mockMvc.perform(get("/api/v1/me/portal/invoices")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode invoicesContent =
                objectMapper.readTree(invoicesResult.getResponse().getContentAsString()).get("content");
        assertThat(invoicesContent).hasSize(1);
        assertThat(invoicesContent.get(0).get("id").asText()).isEqualTo(invoiceAId.toString());
        assertThat(new BigDecimal(invoicesContent.get(0).get("totalAmount").asText()))
                .isEqualByComparingTo("152.00");

        MvcResult invoiceDetailResult = mockMvc.perform(get("/api/v1/me/portal/invoices/{id}", invoiceAId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode detailJson = objectMapper.readTree(invoiceDetailResult.getResponse().getContentAsString());
        assertThat(detailJson.get("items")).isNotEmpty();

        // Cannot retrieve Customer B's connection consumption or invoice by ID (FR-POR-001)
        mockMvc.perform(get("/api/v1/me/portal/consumption")
                        .param("serviceConnectionId", connectionBId.toString())
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/me/portal/invoices/{id}", invoiceBId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isNotFound());

        // Unlinked user is forbidden
        mockMvc.perform(get("/api/v1/me/portal/account")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, unlinkedUser))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isForbidden());

        // Cross-tenant header mismatch is denied
        mockMvc.perform(get("/api/v1/me/portal/account")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isForbidden());

        // FR-POR-002: Customer submits service request for own connection and views progress
        MvcResult createdReq = mockMvc.perform(post("/api/v1/me/portal/service-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"serviceConnectionId":"%s","issueType":"LEAK_REPORT","description":"Meter box dripping","priority":"HIGH"}
                                """,
                                connectionAId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID reqId = UUID.fromString(
                objectMapper.readTree(createdReq.getResponse().getContentAsString()).get("id").asText());

        MvcResult listedReqs = mockMvc.perform(get("/api/v1/me/portal/service-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(listedReqs.getResponse().getContentAsString()).get("content"))
                .hasSize(1);

        mockMvc.perform(get("/api/v1/me/portal/service-requests/{id}", reqId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk());

        // Cannot submit service request for Customer B's connection
        mockMvc.perform(post("/api/v1/me/portal/service-requests")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"serviceConnectionId":"%s","issueType":"LEAK_REPORT","description":"Other conn","priority":"NORMAL"}
                                """,
                                connectionBId))
                        .with(csrf()))
                .andExpect(status().isNotFound());

        // FR-SUP-001: Customer opens support ticket for own connection and tracks status
        MvcResult createdTicket = mockMvc.perform(post("/api/v1/me/support/tickets")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"serviceConnectionId":"%s","category":"BILLING","subject":"Wrong charge","description":"Invoice amount looks high","priority":"HIGH"}
                                """,
                                connectionAId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        UUID ticketId = UUID.fromString(
                objectMapper.readTree(createdTicket.getResponse().getContentAsString()).get("id").asText());

        MvcResult listedTickets = mockMvc.perform(get("/api/v1/me/support/tickets")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(listedTickets.getResponse().getContentAsString()).get("content"))
                .hasSize(1);

        mockMvc.perform(get("/api/v1/me/support/tickets/{id}", ticketId)
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/me/support/tickets")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, portalUserA))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"serviceConnectionId":"%s","category":"SERVICE","subject":"Other conn","description":"Not mine","priority":"NORMAL"}
                                """,
                                connectionBId))
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/me/support/tickets")
                        .with(TenantTestAuthentication.memberOfTenantAs(tenantId, unlinkedUser))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isForbidden());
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

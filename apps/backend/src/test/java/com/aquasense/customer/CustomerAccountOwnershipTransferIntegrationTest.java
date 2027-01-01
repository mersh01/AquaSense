package com.aquasense.customer;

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
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerAccountOwnershipTransferIntegrationTest extends PostgresIntegrationTest {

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
    private UUID orgUnitId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create(
                        "Ownership Tenant",
                        "TEN-OWN-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("own-admin-01", "own@example.com", "Ownership Admin");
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

        MvcResult unit = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {"name":"North","code":"NORTH","levelId":"%s","status":"ACTIVE"}
                                """,
                                levelId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        orgUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    void rejectsCrossTenantOwnershipHistoryAccess() throws Exception {
        UUID otherTenantId = tenantManagementService
                .create(
                        "Other Ownership Tenant",
                        "TEN-OWN-X-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        UUID customerId = registerCustomer("CUS-X-OWN", "Cross Owner Corp");
        UUID accountId = defaultAccountId(customerId, "CUS-X-OWN");

        mockMvc.perform(get("/api/v1/customer-accounts/{accountId}/ownership-history", accountId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void transferOwnershipUpdatesAccountConnectionsAndRetainsHistory() throws Exception {
        UUID customerA = registerCustomer("CUS-A-1", "Seller Corp");
        UUID customerB = registerCustomer("CUS-B-1", "Buyer Corp");
        UUID accountId = defaultAccountId(customerA, "CUS-A-1");
        UUID connectionId = registerConnection(customerA, accountId, "CONN-OWN-1");
        Instant transferAt = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

        mockMvc.perform(post("/api/v1/customers/{customerId}/accounts/{accountId}/ownership-transfers", customerA, accountId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "targetCustomerId": "%s",
                                  "effectiveFrom": "%s",
                                  "reason": "Property sale"
                                }
                                """,
                                customerB,
                                transferAt))
                        .with(csrf()))
                .andExpect(status().isOk());

        var accountsForB = objectMapper.readTree(mockMvc.perform(get("/api/v1/customers/{customerId}/accounts", customerB)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(accountsForB).hasSize(2);
        assertThat(accountsForB.findValuesAsText("id")).contains(accountId.toString());

        var accountsForA = objectMapper.readTree(mockMvc.perform(get("/api/v1/customers/{customerId}/accounts", customerA)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(accountsForA).isEmpty();

        var connection = objectMapper.readTree(mockMvc.perform(get("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(connection.get("customerId").asText()).isEqualTo(customerB.toString());

        var history = objectMapper.readTree(mockMvc.perform(
                                get("/api/v1/customer-accounts/{accountId}/ownership-history", accountId)
                                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
        assertThat(history).hasSize(2);
        assertThat(history.get(0).get("customerId").asText()).isEqualTo(customerA.toString());
        assertThat(history.get(0).get("effectiveUntil").asText()).isEqualTo(transferAt.toString());
        assertThat(history.get(1).get("customerId").asText()).isEqualTo(customerB.toString());
        assertThat(history.get(1).get("transferReason").asText()).isEqualTo("Property sale");
    }

    private UUID registerCustomer(String number, String name) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "customerNumber": "%s",
                                  "customerType": "BUSINESS",
                                  "fullName": "%s"
                                }
                                """,
                                number, name))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID defaultAccountId(UUID customerId, String customerNumber) throws Exception {
        var accounts = objectMapper.readTree(mockMvc.perform(get("/api/v1/customers/{customerId}/accounts", customerId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        String expectedNumber = customerNumber + "-A1";
        for (int i = 0; i < accounts.size(); i++) {
            if (expectedNumber.equals(accounts.get(i).get("accountNumber").asText())) {
                return UUID.fromString(accounts.get(i).get("id").asText());
            }
        }
        throw new AssertionError("Default account not found for " + customerNumber);
    }

    private UUID registerConnection(UUID customerId, UUID accountId, String connectionNumber) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/service-connections")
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
                                  "serviceType": "POTABLE_WATER",
                                  "serviceAddress": "Main Street"
                                }
                                """,
                                customerId, accountId, orgUnitId, connectionNumber))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText());
    }
}
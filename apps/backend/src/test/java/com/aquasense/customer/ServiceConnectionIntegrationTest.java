package com.aquasense.customer;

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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ServiceConnectionIntegrationTest extends PostgresIntegrationTest {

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
                .create("Conn Tenant", "TEN-CON-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("conn-admin-8001", "conn@example.com", "Conn Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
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
    void registersServiceConnectionLinkedToAccountAndOrgUnit() throws Exception {
        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-CONN-1",
                                  "customerType": "BUSINESS",
                                  "fullName": "Conn Corp"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID customerId =
                UUID.fromString(objectMapper.readTree(customer.getResponse().getContentAsString())
                        .get("id")
                        .asText());

        MvcResult accounts = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/api/v1/customers/{id}/accounts", customerId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());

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
                                  "connectionNumber": "SC-001",
                                  "serviceType": "POTABLE_WATER",
                                  "serviceAddress": "Main St 1"
                                }
                                """,
                                customerId, accountId, orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(connection.getResponse().getContentAsString());
        assertThat(body.get("connectionNumber").asText()).isEqualTo("SC-001");
        assertThat(body.get("organizationUnitId").asText()).isEqualTo(orgUnitId.toString());

        UUID connectionId = UUID.fromString(body.get("id").asText());

        mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                                        "/api/v1/service-connections/{id}", connectionId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"status":"SUSPENDED","notes":"Non-payment"}
                                        """)
                                .with(csrf()))
                .andExpect(status().isOk());

        MvcResult history = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/api/v1/service-connections/{id}/status-history", connectionId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode historyBody = objectMapper.readTree(history.getResponse().getContentAsString());
        assertThat(historyBody.isArray()).isTrue();
        assertThat(historyBody.size()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void registersServiceConnectionWithOptionalCoordinatesAtCreate() throws Exception {
        MvcResult customer = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "CUS-CONN-2",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "Map User"
                                }
                                """)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        UUID customerId =
                UUID.fromString(objectMapper.readTree(customer.getResponse().getContentAsString())
                        .get("id")
                        .asText());

        MvcResult accounts = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                        "/api/v1/customers/{id}/accounts", customerId)
                                .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());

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
                                  "connectionNumber": "SC-MAP-1",
                                  "serviceType": "POTABLE_WATER",
                                  "serviceAddress": "Bole Rd",
                                  "serviceLatitude": 9.0100,
                                  "serviceLongitude": 38.7600,
                                  "serviceLocationSource": "REGISTRATION"
                                }
                                """,
                                customerId, accountId, orgUnitId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(connection.getResponse().getContentAsString());
        assertThat(body.get("serviceLatitude").decimalValue()).isEqualByComparingTo("9.0100");
        assertThat(body.get("serviceLongitude").decimalValue()).isEqualByComparingTo("38.7600");
        assertThat(body.get("serviceLocationSource").asText()).isEqualTo("REGISTRATION");
    }
}
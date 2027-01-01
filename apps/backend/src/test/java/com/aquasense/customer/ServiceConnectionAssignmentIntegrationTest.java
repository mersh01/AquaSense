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
class ServiceConnectionAssignmentIntegrationTest extends PostgresIntegrationTest {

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
    private UUID northOrgUnitId;
    private UUID levelId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create(
                        "Assignment Tenant",
                        "TEN-ASN-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        var admin = userIdentityService.findOrCreate("asn-admin-01", "asn@example.com", "Assignment Admin");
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
        levelId = UUID.fromString(
                objectMapper.readTree(level.getResponse().getContentAsString()).get("id").asText());

        northOrgUnitId = createOrgUnit("NORTH", "North");
    }

    @Test
    void organizationTransferAndHistoricalSnapshot() throws Exception {
        UUID southOrgUnitId = createOrgUnit("SOUTH", "South");
        UUID customerId = registerCustomer("CUS-ASN-1", "Assign Corp");
        UUID accountId = defaultAccountId(customerId, "CUS-ASN-1");
        UUID connectionId = registerConnection(customerId, accountId, "CONN-ASN-1", northOrgUnitId);
        Instant transferAt = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        Instant snapshotAfterTransfer = transferAt.plus(1, ChronoUnit.DAYS);

        mockMvc.perform(post("/api/v1/service-connections/{id}/organization-transfers", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "targetOrganizationUnitId": "%s",
                                  "effectiveFrom": "%s",
                                  "reason": "Territory realignment"
                                }
                                """,
                                southOrgUnitId,
                                transferAt))
                        .with(csrf()))
                .andExpect(status().isOk());

        JsonNode connection = objectMapper.readTree(mockMvc.perform(get("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(connection.get("organizationUnitId").asText()).isEqualTo(southOrgUnitId.toString());

        JsonNode history = objectMapper.readTree(mockMvc.perform(
                                get("/api/v1/service-connections/{id}/organization-assignment-history", connectionId)
                                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
        assertThat(history).hasSize(2);
        assertThat(history.get(0).get("organizationUnitId").asText()).isEqualTo(northOrgUnitId.toString());
        assertThat(history.get(0).get("organizationUnitName").asText()).isEqualTo("North");
        assertThat(history.get(0).get("effectiveUntil").asText()).isEqualTo(transferAt.toString());
        assertThat(history.get(1).get("organizationUnitId").asText()).isEqualTo(southOrgUnitId.toString());
        assertThat(history.get(1).get("organizationUnitName").asText()).isEqualTo("South");

        Instant snapshotBeforeTransfer =
                Instant.parse(history.get(0).get("effectiveFrom").asText()).plusSeconds(60);

        JsonNode beforeSnapshot = objectMapper.readTree(mockMvc.perform(
                                get("/api/v1/service-connections/{id}/assignments/at", connectionId)
                                        .param("effectiveAt", snapshotBeforeTransfer.toString())
                                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
        assertThat(beforeSnapshot.get("organizationUnitId").asText()).isEqualTo(northOrgUnitId.toString());

        JsonNode afterSnapshot = objectMapper.readTree(mockMvc.perform(
                                get("/api/v1/service-connections/{id}/assignments/at", connectionId)
                                        .param("effectiveAt", snapshotAfterTransfer.toString())
                                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
        assertThat(afterSnapshot.get("organizationUnitId").asText()).isEqualTo(southOrgUnitId.toString());
    }

    @Test
    void rejectsCrossTenantAssignmentHistoryAccess() throws Exception {
        UUID otherTenantId = tenantManagementService
                .create(
                        "Other Assignment Tenant",
                        "TEN-ASN-X-" + UUID.randomUUID().toString().substring(0, 8),
                        "UTC",
                        "ETB")
                .getId();
        UUID customerId = registerCustomer("CUS-X-1", "Cross Tenant Corp");
        UUID accountId = defaultAccountId(customerId, "CUS-X-1");
        UUID connectionId = registerConnection(customerId, accountId, "CONN-X-1", northOrgUnitId);

        mockMvc.perform(get("/api/v1/service-connections/{id}/organization-assignment-history", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/service-connections/{id}/assignments/at", connectionId)
                        .param("effectiveAt", "2026-06-01T00:00:00Z")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isForbidden());
    }

    @Test
    void assignsServiceAreaWithinOrgSubtree() throws Exception {
        UUID customerId = registerCustomer("CUS-AREA-1", "Area Corp");
        UUID accountId = defaultAccountId(customerId, "CUS-AREA-1");
        UUID connectionId = registerConnection(customerId, accountId, "CONN-AREA-1", northOrgUnitId);

        UUID boundaryId = createServiceBoundary(northOrgUnitId, "North polygon");
        Instant assignedAt = Instant.now().plus(1, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);

        mockMvc.perform(post("/api/v1/service-connections/{id}/service-area-assignments", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "serviceBoundaryId": "%s",
                                  "effectiveFrom": "%s",
                                  "reason": "Mapped to district"
                                }
                                """,
                                boundaryId,
                                assignedAt))
                        .with(csrf()))
                .andExpect(status().isOk());

        JsonNode connection = objectMapper.readTree(mockMvc.perform(get("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(connection.get("serviceBoundaryId").asText()).isEqualTo(boundaryId.toString());

        JsonNode snapshot = objectMapper.readTree(mockMvc.perform(
                                get("/api/v1/service-connections/{id}/assignments/at", connectionId)
                                        .param("effectiveAt", assignedAt.plus(1, ChronoUnit.DAYS).toString())
                                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
        assertThat(snapshot.get("serviceBoundaryId").asText()).isEqualTo(boundaryId.toString());

        JsonNode areaHistory = objectMapper.readTree(mockMvc.perform(
                                get("/api/v1/service-connections/{id}/service-area-assignment-history", connectionId)
                                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString());
        assertThat(areaHistory.get(areaHistory.size() - 1).get("serviceBoundaryName").asText())
                .isEqualTo("North polygon");

        JsonNode boundary = objectMapper.readTree(mockMvc.perform(get("/api/v1/gis/service-boundaries/{id}", boundaryId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(boundary.get("organizationUnitName").asText()).isEqualTo("North");
    }

    private UUID createOrgUnit(String code, String name) throws Exception {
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

    private UUID createServiceBoundary(UUID organizationUnitId, String name) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/gis/service-boundaries")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format(
                                """
                                {
                                  "organizationUnitId":"%s",
                                  "name":"%s",
                                  "boundaryGeojson":{
                                    "type":"Polygon",
                                    "coordinates":[[[38.74,9.03],[38.75,9.03],[38.75,9.04],[38.74,9.04],[38.74,9.03]]]
                                  }
                                }
                                """,
                                organizationUnitId, name))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText());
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

    private UUID registerConnection(
            UUID customerId, UUID accountId, String connectionNumber, UUID organizationUnitId) throws Exception {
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
                                customerId, accountId, organizationUnitId, connectionNumber))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText());
    }
}
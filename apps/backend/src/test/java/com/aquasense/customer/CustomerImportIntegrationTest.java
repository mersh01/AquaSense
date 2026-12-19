package com.aquasense.customer;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.customer.application.CustomerImportService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.shared.tenant.TenantContext;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerImportIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

    @Autowired
    private AuthorizationService authorizationService;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID tenantId;
    private UUID otherTenantId;
    private UUID organizationUnitId;

    @BeforeEach
    void setUp() throws Exception {
        tenantId = tenantManagementService
                .create("Import Tenant", "TEN-IMP-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        otherTenantId = tenantManagementService
                .create("Other Import Tenant", "TEN-IMPO-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();

        var admin = userIdentityService.findOrCreate("import-admin", "import@example.com", "Import Admin");
        tenantMembershipService.grantMembership(tenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(otherTenantId, admin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);

        MvcResult level = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Zone","code":"ZONE","depth":1}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        UUID levelId = UUID.fromString(
                objectMapper.readTree(level.getResponse().getContentAsString()).get("id").asText());

        MvcResult unit = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Import Unit",
                                  "code": "IMP-UNIT",
                                  "levelId": "%s",
                                  "status": "ACTIVE"
                                }
                                """
                                .formatted(levelId)))
                .andExpect(status().isCreated())
                .andReturn();
        organizationUnitId = UUID.fromString(
                objectMapper.readTree(unit.getResponse().getContentAsString()).get("id").asText());
    }

    @Test
    void requiresConnectionPermissionBeforeWritingAnyRowsInEitherFormat() throws Exception {
        String subject = "import-customer-only";
        var importer = userIdentityService.findOrCreate(subject, "customer-import@example.com", "Customer Importer");
        var admin = userIdentityService.getByIdentityProviderId("import-admin");
        tenantMembershipService.grantMembership(tenantId, importer.getId(), AuthorizationService.ROLE_TENANT_MEMBER);
        TenantContext.setTenantId(tenantId);
        try {
            var role = authorizationService.createCustomRole(tenantId, "Customer import", "CUSTOMER_IMPORT", null);
            authorizationService.replaceRolePermissions(
                    tenantId, role.getId(), List.of("customer.create", "organization.manage"), admin.getId());
            authorizationService.assignInitialRoleByCode(tenantId, importer.getId(), role.getCode());
        } finally {
            TenantContext.clear();
        }

        // Use persisted membership and permissions, without a development tenant authority.
        mockMvc.perform(post("/api/v1/customers/import")
                        .with(user(subject)).with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rows":[
                                  {"customerNumber":"CHECK-1","customerType":"INDIVIDUAL","fullName":"First"},
                                  {"customerNumber":"CHECK-2","customerType":"BUSINESS","fullName":"Second",
                                   "connection":{"connectionNumber":"SC-CHECK","organizationUnitId":"%s",
                                                 "serviceType":"POTABLE_WATER"}}]}
                                """.formatted(organizationUnitId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/customers/import/csv")
                        .with(user(subject)).with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()).contentType("text/csv")
                        .content("""
                                customer_number,customer_type,full_name,connection_number,organization_unit_id,service_type
                                CHECK-3,INDIVIDUAL,Third,,,
                                CHECK-4,BUSINESS,Fourth,SC-CSV-CHECK,%s,POTABLE_WATER
                                """.formatted(organizationUnitId)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/customers").param("q", "CHECK-")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(post("/api/v1/customers/import")
                        .with(user(subject)).with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rows":[{"customerNumber":"CHECK-1","customerType":"INDIVIDUAL","fullName":"First"}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(1));
        mockMvc.perform(post("/api/v1/customers/import/csv")
                        .with(user(subject)).with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()).contentType("text/csv")
                        .content("""
                                customer_number,customer_type,full_name,connection_number,organization_unit_id,service_type
                                CHECK-3,INDIVIDUAL,Third,,,
                                ,,,,,
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(1))
                .andExpect(jsonPath("$.failedRowCount").value(1))
                .andExpect(jsonPath("$.errorCount").value(3));
    }

    @Test
    void importsCustomersWithPartialErrorsAndEnforcesTenantIsolation() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/customers/import")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rows": [
                                    {
                                      "customerNumber": "IMP-001",
                                      "customerType": "INDIVIDUAL",
                                      "fullName": "Import One",
                                      "connection": {
                                        "connectionNumber": "SC-IMP-001",
                                        "organizationUnitId": "%s",
                                        "serviceType": "POTABLE_WATER",
                                        "serviceAddress": "Addr 1"
                                      }
                                    },
                                    {
                                      "customerNumber": "IMP-001",
                                      "customerType": "INDIVIDUAL",
                                      "fullName": "Duplicate in batch"
                                    },
                                    {
                                      "customerNumber": "IMP-002",
                                      "customerType": "BUSINESS",
                                      "fullName": "Import Two"
                                    }
                                  ]
                                }
                                """
                                .formatted(organizationUnitId)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("submittedCount").asInt()).isEqualTo(3);
        assertThat(body.get("successCount").asInt()).isEqualTo(2);
        assertThat(body.get("failedRowCount").asInt()).isEqualTo(1);
        assertThat(body.get("errorCount").asInt()).isEqualTo(1);
        assertThat(body.get("errors").get(0).get("code").asText()).isEqualTo("VALIDATION");
        assertThat(body.get("successes").get(0).get("serviceConnectionId").asText()).isNotBlank();

        mockMvc.perform(get("/api/v1/customers")
                        .param("q", "IMP-")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andExpect(mvcResult -> {
                    JsonNode page = objectMapper.readTree(mvcResult.getResponse().getContentAsString());
                    assertThat(page.get("totalElements").asInt()).isEqualTo(2);
                });

        mockMvc.perform(get("/api/v1/customers")
                        .param("q", "IMP-")
                        .with(TenantTestAuthentication.memberOfTenant(otherTenantId))
                        .with(TenantTestAuthentication.withTenantHeader(otherTenantId)))
                .andExpect(status().isOk())
                .andExpect(mvcResult -> {
                    JsonNode page = objectMapper.readTree(mvcResult.getResponse().getContentAsString());
                    assertThat(page.get("totalElements").asInt()).isZero();
                });

        mockMvc.perform(post("/api/v1/customers/import")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "rows": [
                                    {
                                      "customerNumber": "IMP-002",
                                      "customerType": "BUSINESS",
                                      "fullName": "Already persisted"
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(mvcResult -> {
                    JsonNode retry = objectMapper.readTree(mvcResult.getResponse().getContentAsString());
                    assertThat(retry.get("successCount").asInt()).isZero();
                    assertThat(retry.get("errors").get(0).get("code").asText()).isEqualTo("VALIDATION");
                });
    }

    @Test
    void importsCustomersFromCsvEndpoint() throws Exception {
        String csv =
                """
                customer_number,customer_type,full_name,connection_number,organization_unit_id,service_type,service_address
                CSV-001,INDIVIDUAL,CSV Customer One,SC-CSV-001,%s,POTABLE_WATER,Addr CSV
                CSV-002,BUSINESS,CSV Customer Two,,,,
                """
                        .formatted(organizationUnitId);

        MvcResult result = mockMvc.perform(post("/api/v1/customers/import/csv")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType("text/csv")
                        .content(csv))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.get("successCount").asInt()).isEqualTo(2);
        assertThat(body.get("successes").get(0).get("serviceConnectionId").asText()).isNotBlank();
        assertThat(body.get("successes").get(1).get("serviceConnectionId").isNull()).isTrue();
    }

    @Test
    void importsCustomerWithConnectionCoordinates() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/customers/import")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                  "rows": [
                                    {
                                      "customerNumber": "IMP-GEO-1",
                                      "customerType": "INDIVIDUAL",
                                      "fullName": "Geo Import",
                                      "connection": {
                                        "connectionNumber": "SC-IMP-GEO",
                                        "organizationUnitId": "%s",
                                        "serviceType": "POTABLE_WATER",
                                        "serviceLatitude": 9.02,
                                        "serviceLongitude": 38.77,
                                        "serviceLocationSource": "IMPORT"
                                      }
                                    }
                                  ]
                                }
                                """
                                        .formatted(organizationUnitId)))
                .andExpect(status().isOk())
                .andReturn();

        UUID connectionId = UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("successes")
                .get(0)
                .get("serviceConnectionId")
                .asText());

        MvcResult connection = mockMvc.perform(get("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(connection.getResponse().getContentAsString());
        assertThat(body.get("serviceLatitude").decimalValue()).isEqualByComparingTo("9.02");
        assertThat(body.get("serviceLongitude").decimalValue()).isEqualByComparingTo("38.77");
        assertThat(body.get("serviceLocationSource").asText()).isEqualTo("IMPORT");
    }

    @Test
    void importsConnectionCoordinatesFromCsv() throws Exception {
        String csv =
                """
                customer_number,customer_type,full_name,connection_number,organization_unit_id,service_type,service_latitude,service_longitude
                CSV-GEO-1,INDIVIDUAL,CSV Geo,SC-CSV-GEO,%s,POTABLE_WATER,9.03,38.78
                """
                        .formatted(organizationUnitId);

        MvcResult result = mockMvc.perform(post("/api/v1/customers/import/csv")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType("text/csv")
                        .content(csv))
                .andExpect(status().isOk())
                .andReturn();

        UUID connectionId = UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("successes")
                .get(0)
                .get("serviceConnectionId")
                .asText());

        JsonNode connection = objectMapper.readTree(mockMvc.perform(get("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());

        assertThat(connection.get("serviceLatitude").decimalValue()).isEqualByComparingTo("9.03");
        assertThat(connection.get("serviceLongitude").decimalValue()).isEqualByComparingTo("38.78");
    }

    @Test
    void csvImportReturnsBadRequestForInvalidHeader() throws Exception {
        mockMvc.perform(post("/api/v1/customers/import/csv")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType("text/csv")
                        .content("onlyOneColumn\nvalue"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsJsonImportExceedingMaxRows() throws Exception {
        StringBuilder rows = new StringBuilder("[");
        for (int i = 0; i < CustomerImportService.MAX_ROWS_PER_REQUEST + 1; i++) {
            if (i > 0) {
                rows.append(',');
            }
            rows.append("""
                    {"customerNumber":"BULK-%d","customerType":"INDIVIDUAL","fullName":"Bulk %d"}
                    """.formatted(i, i));
        }
        rows.append(']');
        mockMvc.perform(post("/api/v1/customers/import")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rows\":" + rows + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsCsvImportExceedingMaxRows() throws Exception {
        StringBuilder csv = new StringBuilder("customer_number,customer_type,full_name\n");
        for (int i = 0; i <= CustomerImportService.MAX_ROWS_PER_REQUEST; i++) {
            csv.append("CSV-BULK-").append(i).append(",INDIVIDUAL,Bulk ").append(i).append('\n');
        }
        mockMvc.perform(post("/api/v1/customers/import/csv")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType("text/csv")
                        .content(csv.toString()))
                .andExpect(status().isBadRequest());
    }
}
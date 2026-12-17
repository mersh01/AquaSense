package com.aquasense.organization;

import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.PostgresIntegrationTest;
import com.aquasense.support.TenantTestAuthentication;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Properties;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies PostgreSQL RLS policies under the restricted {@code aquasense_app} role (KI-06).
 * Application integration tests use the superuser datasource and do not exercise RLS.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrganizationRowLevelSecurityIntegrationTest extends PostgresIntegrationTest {

    private static final UUID SEED_DEVICE_MODEL_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static final String APP_USER = "aquasense_app";
    private static final String APP_PASSWORD = "aquasense_test_password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantManagementService tenantManagementService;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${spring.datasource.url}")
    private String jdbcUrl;

    private UUID tenantA;
    private UUID tenantB;
    private UUID tenantALevelId;
    private UUID tenantBLevelId;

    @BeforeEach
    void setUp() throws Exception {
        tenantA = tenantManagementService
                .create("RLS A", "TEN-RLS-A-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        tenantB = tenantManagementService
                .create("RLS B", "TEN-RLS-B-" + UUID.randomUUID().toString().substring(0, 8), "UTC", "ETB")
                .getId();
        tenantALevelId = createRootLevel(tenantA, "Zone-A", "ZONE-A");
        tenantBLevelId = createRootLevel(tenantB, "Zone-B", "ZONE-B");
    }

    @Test
    void aquasenseAppRoleSeesOnlyRowsForConfiguredTenantContext() throws Exception {
        try (Connection connection = appConnection();
                ResultSet rs =
                        connection.createStatement().executeQuery("SELECT current_user, rolbypassrls FROM pg_roles WHERE rolname = current_user")) {
            rs.next();
            assertThat(rs.getString(1)).isEqualTo(APP_USER);
            assertThat(rs.getBoolean(2)).isFalse();
        }

        assertThat(countOrganizationLevelsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countOrganizationLevelsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countOrganizationLevelsAsAppUser(null)).isZero();

        List<String> codesForA = listOrganizationLevelCodesAsAppUser(tenantA);
        assertThat(codesForA).containsExactly("ZONE-A");
        assertThat(listOrganizationLevelCodesAsAppUser(tenantB)).containsExactly("ZONE-B");
    }

    @Test
    void customersTableIsolatedUnderAquasenseAppRole() throws Exception {
        createCustomer(tenantA, "CUS-A");
        createCustomer(tenantB, "CUS-B");

        assertThat(countCustomersAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countCustomersAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countCustomersAsAppUser(null)).isZero();
        assertThat(listCustomerNumbersAsAppUser(tenantA)).containsExactly("CUS-A");
        assertThat(listCustomerNumbersAsAppUser(tenantB)).containsExactly("CUS-B");
    }

    @Test
    void customerAccountsTableIsolatedUnderAquasenseAppRole() throws Exception {
        createCustomer(tenantA, "CUS-AC-A");
        createCustomer(tenantB, "CUS-AC-B");

        assertThat(countCustomerAccountsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countCustomerAccountsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countCustomerAccountsAsAppUser(null)).isZero();
        assertThat(listCustomerAccountNumbersAsAppUser(tenantA)).containsExactly("CUS-AC-A-A1");
        assertThat(listCustomerAccountNumbersAsAppUser(tenantB)).containsExactly("CUS-AC-B-A1");
    }

    @Test
    void organizationUnitsTableIsolatedUnderAquasenseAppRole() throws Exception {
        createOrganizationUnit(tenantA, tenantALevelId, "Unit A", "UNIT-A");
        createOrganizationUnit(tenantB, tenantBLevelId, "Unit B", "UNIT-B");

        assertThat(countOrganizationUnitsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countOrganizationUnitsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countOrganizationUnitsAsAppUser(null)).isZero();
        assertThat(listOrganizationUnitCodesAsAppUser(tenantA)).containsExactly("UNIT-A");
        assertThat(listOrganizationUnitCodesAsAppUser(tenantB)).containsExactly("UNIT-B");
    }

    @Test
    void serviceConnectionsTableIsolatedUnderAquasenseAppRole() throws Exception {
        createServiceConnection(tenantA, tenantALevelId, "CONN-A");
        createServiceConnection(tenantB, tenantBLevelId, "CONN-B");

        assertThat(countServiceConnectionsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countServiceConnectionsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countServiceConnectionsAsAppUser(null)).isZero();
        assertThat(listServiceConnectionNumbersAsAppUser(tenantA)).containsExactly("CONN-A");
        assertThat(listServiceConnectionNumbersAsAppUser(tenantB)).containsExactly("CONN-B");
    }

    @Test
    void devicesTableIsolatedUnderAquasenseAppRole() throws Exception {
        registerDevice(tenantA, "SN-RLS-A", "mqtt/rls/a");
        registerDevice(tenantB, "SN-RLS-B", "mqtt/rls/b");

        assertThat(countDevicesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countDevicesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countDevicesAsAppUser(null)).isZero();
        assertThat(listDeviceSerialNumbersAsAppUser(tenantA)).containsExactly("SN-RLS-A");
        assertThat(listDeviceSerialNumbersAsAppUser(tenantB)).containsExactly("SN-RLS-B");
    }

    @Test
    void supportTicketsTableIsolatedUnderAquasenseAppRole() throws Exception {
        CustomerConnectionIds idsA = createServiceConnectionReturningIds(tenantA, tenantALevelId, "CONN-A");
        CustomerConnectionIds idsB = createServiceConnectionReturningIds(tenantB, tenantBLevelId, "CONN-B");
        createSupportTicket(tenantA, idsA.customerId(), idsA.connectionId(), "SUBJ-A");
        createSupportTicket(tenantB, idsB.customerId(), idsB.connectionId(), "SUBJ-B");

        assertThat(countSupportTicketsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countSupportTicketsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countSupportTicketsAsAppUser(null)).isZero();
        assertThat(listSupportTicketSubjectsAsAppUser(tenantA)).containsExactly("SUBJ-A");
        assertThat(listSupportTicketSubjectsAsAppUser(tenantB)).containsExactly("SUBJ-B");
    }

    private record CustomerConnectionIds(UUID customerId, UUID connectionId) {}

    private int countCustomersAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM customers")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countCustomerAccountsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM customer_accounts")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listCustomerAccountNumbersAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> numbers = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT account_number FROM customer_accounts ORDER BY account_number")) {
                while (rs.next()) {
                    numbers.add(rs.getString(1));
                }
            }
            return numbers;
        }
    }

    private List<String> listCustomerNumbersAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> numbers = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT customer_number FROM customers ORDER BY customer_number")) {
                while (rs.next()) {
                    numbers.add(rs.getString(1));
                }
            }
            return numbers;
        }
    }

    private int countOrganizationUnitsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM organization_units")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listOrganizationUnitCodesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> codes = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT code FROM organization_units ORDER BY code")) {
                while (rs.next()) {
                    codes.add(rs.getString(1));
                }
            }
            return codes;
        }
    }

    private int countServiceConnectionsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM service_connections")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listServiceConnectionNumbersAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> numbers = new ArrayList<>();
            try (ResultSet rs = connection.createStatement()
                    .executeQuery("SELECT connection_number FROM service_connections ORDER BY connection_number")) {
                while (rs.next()) {
                    numbers.add(rs.getString(1));
                }
            }
            return numbers;
        }
    }

    private void registerDevice(UUID tenantId, String serialNumber, String externalDeviceId) throws Exception {
        mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "%s",
                                  "externalDeviceId": "%s"
                                }
                                """
                                .formatted(SEED_DEVICE_MODEL_ID, serialNumber, externalDeviceId)))
                .andExpect(status().isCreated());
    }

    private int countDevicesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM devices")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listDeviceSerialNumbersAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> serials = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT serial_number FROM devices ORDER BY serial_number")) {
                while (rs.next()) {
                    serials.add(rs.getString(1));
                }
            }
            return serials;
        }
    }

    private int countSupportTicketsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM support_tickets")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listSupportTicketSubjectsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> subjects = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT subject FROM support_tickets ORDER BY subject")) {
                while (rs.next()) {
                    subjects.add(rs.getString(1));
                }
            }
            return subjects;
        }
    }

    private void createSupportTicket(UUID tenantId, UUID customerId, UUID connectionId, String subject) throws Exception {
        mockMvc.perform(post("/api/v1/support/tickets")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "serviceConnectionId": "%s",
                                  "category": "BILLING",
                                  "subject": "%s",
                                  "description": "RLS isolation test",
                                  "priority": "NORMAL"
                                }
                                """
                                .formatted(customerId, connectionId, subject)))
                .andExpect(status().isCreated());
    }

    private CustomerConnectionIds createServiceConnectionReturningIds(
            UUID tenantId, UUID levelId, String connectionNumber) throws Exception {
        UUID orgUnitId = createOrganizationUnit(tenantId, levelId, "Unit-" + connectionNumber, "UNIT-" + connectionNumber);
        UUID customerId = createCustomerReturningId(tenantId, "CUS-" + connectionNumber);
        MvcResult accounts = mockMvc.perform(get("/api/v1/customers/{id}/accounts", customerId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId)))
                .andExpect(status().isOk())
                .andReturn();
        UUID accountId = UUID.fromString(objectMapper
                .readTree(accounts.getResponse().getContentAsString())
                .get(0)
                .get("id")
                .asText());
        MvcResult connectionResult = mockMvc.perform(post("/api/v1/service-connections")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "accountId": "%s",
                                  "organizationUnitId": "%s",
                                  "connectionNumber": "%s",
                                  "serviceType": "POTABLE_WATER",
                                  "serviceAddress": "RLS test address"
                                }
                                """
                                .formatted(customerId, accountId, orgUnitId, connectionNumber)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID connectionId = UUID.fromString(objectMapper
                .readTree(connectionResult.getResponse().getContentAsString())
                .get("id")
                .asText());
        return new CustomerConnectionIds(customerId, connectionId);
    }

    private void createServiceConnection(UUID tenantId, UUID levelId, String connectionNumber) throws Exception {
        createServiceConnectionReturningIds(tenantId, levelId, connectionNumber);
    }

    private UUID createCustomerReturningId(UUID tenantId, String customerNumber) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "%s",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "RLS Customer %s"
                                }
                                """.formatted(customerNumber, customerNumber)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createOrganizationUnit(UUID tenantId, UUID levelId, String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organization-units")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "code": "%s",
                                  "levelId": "%s",
                                  "status": "ACTIVE"
                                }
                                """.formatted(name, code, levelId)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void createCustomer(UUID tenantId, String customerNumber) throws Exception {
        mockMvc.perform(post("/api/v1/customers")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerNumber": "%s",
                                  "customerType": "INDIVIDUAL",
                                  "fullName": "RLS Customer %s"
                                }
                                """.formatted(customerNumber, customerNumber)))
                .andExpect(status().isCreated());
    }

    private int countOrganizationLevelsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM organization_levels")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listOrganizationLevelCodesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> codes = new ArrayList<>();
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT code FROM organization_levels ORDER BY code")) {
                while (rs.next()) {
                    codes.add(rs.getString(1));
                }
            }
            return codes;
        }
    }

    private Connection appConnection() throws Exception {
        String url = jdbcUrl.replaceAll("[?&]user=[^&]*", "").replaceAll("[?&]password=[^&]*", "");
        Properties props = new Properties();
        props.setProperty("user", APP_USER);
        props.setProperty("password", APP_PASSWORD);
        return DriverManager.getConnection(url, props);
    }

    private void setTenantOnConnection(Connection connection, UUID tenantId) throws Exception {
        String value = tenantId == null ? "" : tenantId.toString();
        try (PreparedStatement ps = connection.prepareStatement("SELECT set_config('app.tenant_id', ?, false)")) {
            ps.setString(1, value);
            ps.execute();
        }
    }

    private UUID createRootLevel(UUID tenantId, String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "code": "%s",
                                  "depth": 1
                                }
                                """.formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }
}
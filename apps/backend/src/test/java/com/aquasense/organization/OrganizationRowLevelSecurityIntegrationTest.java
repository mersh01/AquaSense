package com.aquasense.organization;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.platform.application.PlatformTenantLifecycleService;
import com.aquasense.platform.application.TenantManagementService;
import com.aquasense.support.InventoryCustodyTestSupport;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.Properties;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
    private PlatformTenantLifecycleService platformTenantLifecycleService;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserIdentityService userIdentityService;

    @Autowired
    private TenantMembershipService tenantMembershipService;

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
        var testAdmin =
                userIdentityService.findOrCreate("tenant-user", "tenant-user@aquasense.test", "RLS default admin");
        tenantMembershipService.grantMembership(
                tenantA, testAdmin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(
                tenantB, testAdmin.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        var rlsApprover = userIdentityService.findOrCreate(
                "rls-approver", "rls-approver@aquasense.test", "RLS material approver");
        tenantMembershipService.grantMembership(
                tenantA, rlsApprover.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
        tenantMembershipService.grantMembership(
                tenantB, rlsApprover.getId(), AuthorizationService.ROLE_TENANT_ADMIN);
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
    void tenantSettingsTableIsolatedUnderAquasenseAppRole() throws Exception {
        assertThat(countTenantSettingsAsAppUser(tenantA)).isGreaterThanOrEqualTo(1);
        assertThat(countTenantSettingsAsAppUser(tenantB)).isGreaterThanOrEqualTo(1);
        assertThat(countTenantSettingsAsAppUser(null)).isZero();
    }

    @Test
    void organizationLevelRulesTableIsolatedUnderAquasenseAppRole() throws Exception {
        createChildLevel(tenantA, tenantALevelId, "Woreda A", "WORD-A", 2);
        createChildLevel(tenantB, tenantBLevelId, "Woreda B", "WORD-B", 2);

        assertThat(countOrganizationLevelRulesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countOrganizationLevelRulesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countOrganizationLevelRulesAsAppUser(null)).isZero();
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
    void customerAccountOwnershipHistoryTableIsolatedUnderAquasenseAppRole() throws Exception {
        createServiceConnectionReturningIds(tenantA, tenantALevelId, "OWN-A");
        createServiceConnectionReturningIds(tenantB, tenantBLevelId, "OWN-B");

        assertThat(countCustomerAccountOwnershipHistoryAsAppUser(tenantA)).isGreaterThanOrEqualTo(1);
        assertThat(countCustomerAccountOwnershipHistoryAsAppUser(tenantB)).isGreaterThanOrEqualTo(1);
        assertThat(countCustomerAccountOwnershipHistoryAsAppUser(null)).isZero();
    }

    @Test
    void serviceConnectionOrganizationAssignmentHistoryIsolatedUnderAquasenseAppRole() throws Exception {
        createServiceConnectionReturningIds(tenantA, tenantALevelId, "ORG-A");
        createServiceConnectionReturningIds(tenantB, tenantBLevelId, "ORG-B");

        assertThat(countServiceConnectionOrgAssignmentHistoryAsAppUser(tenantA)).isGreaterThanOrEqualTo(1);
        assertThat(countServiceConnectionOrgAssignmentHistoryAsAppUser(tenantB)).isGreaterThanOrEqualTo(1);
        assertThat(countServiceConnectionOrgAssignmentHistoryAsAppUser(null)).isZero();
    }

    @Test
    void serviceConnectionServiceAreaAssignmentHistoryIsolatedUnderAquasenseAppRole() throws Exception {
        createServiceConnectionReturningIds(tenantA, tenantALevelId, "AREA-A");
        createServiceConnectionReturningIds(tenantB, tenantBLevelId, "AREA-B");

        assertThat(countServiceConnectionAreaAssignmentHistoryAsAppUser(tenantA)).isZero();
        assertThat(countServiceConnectionAreaAssignmentHistoryAsAppUser(tenantB)).isZero();
        assertThat(countServiceConnectionAreaAssignmentHistoryAsAppUser(null)).isZero();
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
    void serviceConnectionStatusHistoryTableIsolatedUnderAquasenseAppRole() throws Exception {
        CustomerConnectionIds idsA = createServiceConnectionReturningIds(tenantA, tenantALevelId, "HIST-A");
        CustomerConnectionIds idsB = createServiceConnectionReturningIds(tenantB, tenantBLevelId, "HIST-B");

        assertThat(countConnStatusHistoryForConnectionAsAppUser(null, idsA.connectionId())).isZero();
        assertThat(countConnStatusHistoryForConnectionAsAppUser(tenantA, idsA.connectionId()))
                .isGreaterThanOrEqualTo(1);
        assertThat(countConnStatusHistoryForConnectionAsAppUser(tenantB, idsB.connectionId()))
                .isGreaterThanOrEqualTo(1);
        assertThat(countConnStatusHistoryForConnectionAsAppUser(tenantA, idsB.connectionId())).isZero();
        assertThat(countConnStatusHistoryForConnectionAsAppUser(tenantB, idsA.connectionId())).isZero();
    }

    @Test
    void serviceConnectionStatusChangeRequestsTableIsolatedUnderAquasenseAppRole() throws Exception {
        enableConnectionStatusChangesRequireApproval(tenantA);
        enableConnectionStatusChangesRequireApproval(tenantB);
        CustomerConnectionIds idsA = createServiceConnectionReturningIds(tenantA, tenantALevelId, "SCREQ-A");
        CustomerConnectionIds idsB = createServiceConnectionReturningIds(tenantB, tenantBLevelId, "SCREQ-B");
        submitPendingConnectionStatusChange(tenantA, idsA.connectionId());
        submitPendingConnectionStatusChange(tenantB, idsB.connectionId());

        assertThat(countConnectionStatusChangeRequestsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countConnectionStatusChangeRequestsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countConnectionStatusChangeRequestsAsAppUser(null)).isZero();
        assertThat(listConnectionStatusChangeRequestToStatusesAsAppUser(tenantA)).containsExactly("SUSPENDED");
        assertThat(listConnectionStatusChangeRequestToStatusesAsAppUser(tenantB)).containsExactly("SUSPENDED");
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
    void deviceCredentialsTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID deviceA = registerDeviceReturningId(tenantA, "SN-CRED-A", "mqtt/rls/cred/a");
        UUID deviceB = registerDeviceReturningId(tenantB, "SN-CRED-B", "mqtt/rls/cred/b");
        provisionDeviceCredential(tenantA, deviceA);
        provisionDeviceCredential(tenantB, deviceB);

        assertThat(countDeviceCredentialsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countDeviceCredentialsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countDeviceCredentialsAsAppUser(null)).isZero();
    }

    @Test
    void deviceInstallationsTableIsolatedUnderAquasenseAppRole() throws Exception {
        CustomerConnectionIds idsA = createServiceConnectionReturningIds(tenantA, tenantALevelId, "INST-A");
        CustomerConnectionIds idsB = createServiceConnectionReturningIds(tenantB, tenantBLevelId, "INST-B");
        UUID deviceA = registerDeviceReturningId(tenantA, "SN-INST-A", "mqtt/rls/inst/a");
        UUID deviceB = registerDeviceReturningId(tenantB, "SN-INST-B", "mqtt/rls/inst/b");
        UUID installationA = installDeviceReturningId(tenantA, deviceA, idsA.connectionId());
        UUID installationB = installDeviceReturningId(tenantB, deviceB, idsB.connectionId());

        assertThat(countDeviceInstallationsAsAppUser(null)).isZero();
        assertThat(countDeviceInstallationByIdAsAppUser(tenantA, installationA)).isEqualTo(1);
        assertThat(countDeviceInstallationByIdAsAppUser(tenantB, installationB)).isEqualTo(1);
        assertThat(countDeviceInstallationByIdAsAppUser(tenantA, installationB)).isZero();
        assertThat(countDeviceInstallationByIdAsAppUser(tenantB, installationA)).isZero();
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

    @Test
    void alertsTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID unitA = createOrganizationUnit(tenantA, tenantALevelId, "Alert Unit A", "ALT-A");
        UUID unitB = createOrganizationUnit(tenantB, tenantBLevelId, "Alert Unit B", "ALT-B");
        createAlert(tenantA, unitA, "rls-dedupe-a");
        createAlert(tenantB, unitB, "rls-dedupe-b");

        assertThat(countAlertsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countAlertsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countAlertsAsAppUser(null)).isZero();
        assertThat(listAlertDedupeKeysAsAppUser(tenantA)).containsExactly("rls-dedupe-a");
        assertThat(listAlertDedupeKeysAsAppUser(tenantB)).containsExactly("rls-dedupe-b");
    }

    @Test
    void alertHistoryTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID unitA = createOrganizationUnit(tenantA, tenantALevelId, "Alert Hist A", "AH-A");
        UUID unitB = createOrganizationUnit(tenantB, tenantBLevelId, "Alert Hist B", "AH-B");
        UUID alertA = createAlertReturningId(tenantA, unitA, "rls-alert-hist-a");
        UUID alertB = createAlertReturningId(tenantB, unitB, "rls-alert-hist-b");
        acknowledgeAlert(tenantA, alertA);
        acknowledgeAlert(tenantB, alertB);

        assertThat(countAlertHistoryForAlertAsAppUser(null, alertA)).isZero();
        assertThat(countAlertHistoryForAlertAsAppUser(tenantA, alertA)).isGreaterThanOrEqualTo(1);
        assertThat(countAlertHistoryForAlertAsAppUser(tenantB, alertB)).isGreaterThanOrEqualTo(1);
        assertThat(countAlertHistoryForAlertAsAppUser(tenantA, alertB)).isZero();
        assertThat(countAlertHistoryForAlertAsAppUser(tenantB, alertA)).isZero();
    }

    @Test
    void meterReadingsTableIsolatedUnderAquasenseAppRole() throws Exception {
        registerDevice(tenantA, "SN-MR-A", "mqtt/rls/mr/a");
        registerDevice(tenantB, "SN-MR-B", "mqtt/rls/mr/b");
        ingestReading(tenantA, "mqtt/rls/mr/a", "msg-rls-a", 1, Instant.parse("2026-06-01T10:00:00Z"));
        ingestReading(tenantB, "mqtt/rls/mr/b", "msg-rls-b", 1, Instant.parse("2026-06-01T10:00:00Z"));

        assertThat(countMeterReadingsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countMeterReadingsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countMeterReadingsAsAppUser(null)).isZero();
        assertThat(listMeterReadingMessageIdsAsAppUser(tenantA)).containsExactly("msg-rls-a");
        assertThat(listMeterReadingMessageIdsAsAppUser(tenantB)).containsExactly("msg-rls-b");
    }

    @Test
    void meterReadingCorrectionsTableIsolatedUnderAquasenseAppRole() throws Exception {
        registerDevice(tenantA, "SN-MC-A", "mqtt/rls/mc/a");
        registerDevice(tenantB, "SN-MC-B", "mqtt/rls/mc/b");
        UUID readingA = ingestReadingReturningId(tenantA, "mqtt/rls/mc/a", "msg-mc-a", 5, Instant.parse("2026-06-02T10:00:00Z"));
        UUID readingB = ingestReadingReturningId(tenantB, "mqtt/rls/mc/b", "msg-mc-b", 6, Instant.parse("2026-06-02T10:00:00Z"));
        correctMeterReading(tenantA, readingA, 5.5);
        correctMeterReading(tenantB, readingB, 6.5);

        assertThat(countMeterReadingCorrectionsAsAppUser(null)).isZero();
        assertThat(countMeterReadingCorrectionsForReadingAsAppUser(tenantA, readingA)).isEqualTo(1);
        assertThat(countMeterReadingCorrectionsForReadingAsAppUser(tenantB, readingB)).isEqualTo(1);
        assertThat(countMeterReadingCorrectionsForReadingAsAppUser(tenantA, readingB)).isZero();
        assertThat(countMeterReadingCorrectionsForReadingAsAppUser(tenantB, readingA)).isZero();
    }

    @Test
    void invoicesTableIsolatedUnderAquasenseAppRole() throws Exception {
        String invoiceA = issueInvoice(tenantA, tenantALevelId, "A").invoiceNumber();
        String invoiceB = issueInvoice(tenantB, tenantBLevelId, "B").invoiceNumber();

        assertThat(countInvoicesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countInvoicesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countInvoicesAsAppUser(null)).isZero();
        assertThat(listInvoiceNumbersAsAppUser(tenantA)).containsExactly(invoiceA);
        assertThat(listInvoiceNumbersAsAppUser(tenantB)).containsExactly(invoiceB);
    }

    @Test
    void billingInvoiceSequencesTableIsolatedUnderAquasenseAppRole() throws Exception {
        issueInvoice(tenantA, tenantALevelId, "SEQ-A");
        issueInvoice(tenantB, tenantBLevelId, "SEQ-B");

        assertThat(countBillingInvoiceSequencesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countBillingInvoiceSequencesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countBillingInvoiceSequencesAsAppUser(null)).isZero();
        assertThat(billingInvoiceSequenceNextValueAsAppUser(tenantA)).isEqualTo(2L);
        assertThat(billingInvoiceSequenceNextValueAsAppUser(tenantB)).isEqualTo(2L);
    }

    @Test
    void paymentTransactionsTableIsolatedUnderAquasenseAppRole() throws Exception {
        IssuedInvoice invoiceA = issueInvoice(tenantA, tenantALevelId, "PAY-A");
        IssuedInvoice invoiceB = issueInvoice(tenantB, tenantBLevelId, "PAY-B");
        recordManualPayment(tenantA, invoiceA, "RCPT-RLS-A", "idem-rls-a");
        recordManualPayment(tenantB, invoiceB, "RCPT-RLS-B", "idem-rls-b");

        assertThat(countPaymentTransactionsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countPaymentTransactionsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countPaymentTransactionsAsAppUser(null)).isZero();
        assertThat(listPaymentProviderReferencesAsAppUser(tenantA)).containsExactly("RCPT-RLS-A");
        assertThat(listPaymentProviderReferencesAsAppUser(tenantB)).containsExactly("RCPT-RLS-B");
    }

    @Test
    void paymentRefundsTableIsolatedUnderAquasenseAppRole() throws Exception {
        IssuedInvoice invoiceA = issueInvoice(tenantA, tenantALevelId, "RFD-A");
        IssuedInvoice invoiceB = issueInvoice(tenantB, tenantBLevelId, "RFD-B");
        UUID paymentA = recordManualPaymentReturningId(tenantA, invoiceA, "RCPT-RFD-A", "idem-rfd-a");
        UUID paymentB = recordManualPaymentReturningId(tenantB, invoiceB, "RCPT-RFD-B", "idem-rfd-b");
        UUID refundA = createPaymentRefundReturningId(tenantA, paymentA, invoiceA.id(), "1.00", "idem-refund-a");
        UUID refundB = createPaymentRefundReturningId(tenantB, paymentB, invoiceB.id(), "1.00", "idem-refund-b");

        assertThat(countPaymentRefundsAsAppUser(null)).isZero();
        assertThat(countPaymentRefundByIdAsAppUser(tenantA, refundA)).isEqualTo(1);
        assertThat(countPaymentRefundByIdAsAppUser(tenantB, refundB)).isEqualTo(1);
        assertThat(countPaymentRefundByIdAsAppUser(tenantA, refundB)).isZero();
        assertThat(countPaymentRefundByIdAsAppUser(tenantB, refundA)).isZero();
    }

    @Test
    void paymentRefundAllocationsTableIsolatedUnderAquasenseAppRole() throws Exception {
        IssuedInvoice invoiceA = issueInvoice(tenantA, tenantALevelId, "RFDA-A");
        IssuedInvoice invoiceB = issueInvoice(tenantB, tenantBLevelId, "RFDA-B");
        UUID paymentA = recordManualPaymentReturningId(tenantA, invoiceA, "RCPT-RFDA-A", "idem-rfda-a");
        UUID paymentB = recordManualPaymentReturningId(tenantB, invoiceB, "RCPT-RFDA-B", "idem-rfda-b");
        UUID refundA = createPaymentRefundReturningId(tenantA, paymentA, invoiceA.id(), "1.00", "idem-rfda-refund-a");
        UUID refundB = createPaymentRefundReturningId(tenantB, paymentB, invoiceB.id(), "1.00", "idem-rfda-refund-b");

        assertThat(countPaymentRefundAllocationsForRefundAsAppUser(null, refundA)).isZero();
        assertThat(countPaymentRefundAllocationsForRefundAsAppUser(tenantA, refundA)).isEqualTo(1);
        assertThat(countPaymentRefundAllocationsForRefundAsAppUser(tenantB, refundB)).isEqualTo(1);
        assertThat(countPaymentRefundAllocationsForRefundAsAppUser(tenantA, refundB)).isZero();
        assertThat(countPaymentRefundAllocationsForRefundAsAppUser(tenantB, refundA)).isZero();
    }

    @Test
    void workOrdersTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID workOrderA = createWorkOrder(tenantA, tenantALevelId, "WO-A");
        UUID workOrderB = createWorkOrder(tenantB, tenantBLevelId, "WO-B");

        assertThat(countWorkOrdersAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countWorkOrdersAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countWorkOrdersAsAppUser(null)).isZero();
        assertThat(listWorkOrderIdsAsAppUser(tenantA)).containsExactly(workOrderA);
        assertThat(listWorkOrderIdsAsAppUser(tenantB)).containsExactly(workOrderB);
    }

    @Test
    void workOrderStatusHistoryTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID workOrderA = createWorkOrder(tenantA, tenantALevelId, "WOH-A");
        UUID workOrderB = createWorkOrder(tenantB, tenantBLevelId, "WOH-B");

        assertThat(countWorkOrderStatusHistoryForOrderAsAppUser(null, workOrderA)).isZero();
        assertThat(countWorkOrderStatusHistoryForOrderAsAppUser(tenantA, workOrderA)).isGreaterThanOrEqualTo(1);
        assertThat(countWorkOrderStatusHistoryForOrderAsAppUser(tenantB, workOrderB)).isGreaterThanOrEqualTo(1);
        assertThat(countWorkOrderStatusHistoryForOrderAsAppUser(tenantA, workOrderB)).isZero();
        assertThat(countWorkOrderStatusHistoryForOrderAsAppUser(tenantB, workOrderA)).isZero();
    }

    @Test
    void maintenanceRequestsTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID requestA = createMaintenanceRequest(tenantA, tenantALevelId, "MR-A");
        UUID requestB = createMaintenanceRequest(tenantB, tenantBLevelId, "MR-B");

        assertThat(countMaintenanceRequestsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countMaintenanceRequestsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countMaintenanceRequestsAsAppUser(null)).isZero();
        assertThat(listMaintenanceRequestIdsAsAppUser(tenantA)).containsExactly(requestA);
        assertThat(listMaintenanceRequestIdsAsAppUser(tenantB)).containsExactly(requestB);
    }

    @Test
    void preventiveMaintenanceSchedulesTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID scheduleA = createPreventiveMaintenanceSchedule(tenantA, tenantALevelId, "PREV-A");
        UUID scheduleB = createPreventiveMaintenanceSchedule(tenantB, tenantBLevelId, "PREV-B");

        assertThat(countPreventiveMaintenanceSchedulesAsAppUser(null)).isZero();
        assertThat(countPreventiveMaintenanceSchedulesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countPreventiveMaintenanceSchedulesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(listPreventiveMaintenanceScheduleIdsAsAppUser(tenantA)).containsExactly(scheduleA);
        assertThat(listPreventiveMaintenanceScheduleIdsAsAppUser(tenantB)).containsExactly(scheduleB);
    }

    @Test
    void inventoryItemsTableIsolatedUnderAquasenseAppRole() throws Exception {
        registerInventoryItem(tenantA, "ITEM-RLS-A");
        registerInventoryItem(tenantB, "ITEM-RLS-B");

        assertThat(countInventoryItemsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countInventoryItemsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countInventoryItemsAsAppUser(null)).isZero();
        assertThat(listInventoryItemCodesAsAppUser(tenantA)).containsExactly("ITEM-RLS-A");
        assertThat(listInventoryItemCodesAsAppUser(tenantB)).containsExactly("ITEM-RLS-B");
    }

    @Test
    void stockMovementsTableIsolatedUnderAquasenseAppRole() throws Exception {
        recordStockReceipt(tenantA, tenantALevelId, "MV-A", "ITEM-MV-A", "LOC-MV-A", "REF-MV-A");
        recordStockReceipt(tenantB, tenantBLevelId, "MV-B", "ITEM-MV-B", "LOC-MV-B", "REF-MV-B");

        assertThat(countStockMovementsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countStockMovementsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countStockMovementsAsAppUser(null)).isZero();
        assertThat(listStockMovementReferencesAsAppUser(tenantA)).containsExactly("REF-MV-A");
        assertThat(listStockMovementReferencesAsAppUser(tenantB)).containsExactly("REF-MV-B");
    }

    @Test
    void geographicAssetsTableIsolatedUnderAquasenseAppRole() throws Exception {
        createGeographicAsset(tenantA, tenantALevelId, "GIS-RLS-A", "Asset A");
        createGeographicAsset(tenantB, tenantBLevelId, "GIS-RLS-B", "Asset B");

        assertThat(countGeographicAssetsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countGeographicAssetsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countGeographicAssetsAsAppUser(null)).isZero();
        assertThat(listGeographicAssetNamesAsAppUser(tenantA)).containsExactly("Asset A");
        assertThat(listGeographicAssetNamesAsAppUser(tenantB)).containsExactly("Asset B");
    }

    @Test
    void serviceBoundariesTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID unitA = createOrganizationUnit(tenantA, tenantALevelId, "Boundary org A", "BND-ORG-A");
        UUID unitB = createOrganizationUnit(tenantB, tenantBLevelId, "Boundary org B", "BND-ORG-B");
        createServiceBoundary(tenantA, unitA, "Boundary RLS A");
        createServiceBoundary(tenantB, unitB, "Boundary RLS B");

        assertThat(countServiceBoundariesAsAppUser(null)).isZero();
        assertThat(countServiceBoundariesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countServiceBoundariesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(listServiceBoundaryNamesAsAppUser(tenantA)).containsExactly("Boundary RLS A");
        assertThat(listServiceBoundaryNamesAsAppUser(tenantB)).containsExactly("Boundary RLS B");
    }

    @Test
    void geographicAssetLocationHistoryTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID assetA = createGeographicAssetReturningId(tenantA, tenantALevelId, "GLH-A", "Asset GLH A");
        UUID assetB = createGeographicAssetReturningId(tenantB, tenantBLevelId, "GLH-B", "Asset GLH B");
        patchGeographicAssetLocation(tenantA, assetA);
        patchGeographicAssetLocation(tenantB, assetB);

        assertThat(countGeographicAssetLocationHistoryForAssetAsAppUser(null, assetA)).isZero();
        assertThat(countGeographicAssetLocationHistoryForAssetAsAppUser(tenantA, assetA))
                .isGreaterThanOrEqualTo(2);
        assertThat(countGeographicAssetLocationHistoryForAssetAsAppUser(tenantB, assetB))
                .isGreaterThanOrEqualTo(2);
        assertThat(countGeographicAssetLocationHistoryForAssetAsAppUser(tenantA, assetB)).isZero();
        assertThat(countGeographicAssetLocationHistoryForAssetAsAppUser(tenantB, assetA)).isZero();
    }

    @Test
    void storedFilesTableIsolatedUnderAquasenseAppRole() throws Exception {
        uploadStoredFile(tenantA, "evidence-rls-a.jpg");
        uploadStoredFile(tenantB, "evidence-rls-b.jpg");

        assertThat(countStoredFilesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countStoredFilesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countStoredFilesAsAppUser(null)).isZero();
        assertThat(listStoredFileNamesAsAppUser(tenantA)).containsExactly("evidence-rls-a.jpg");
        assertThat(listStoredFileNamesAsAppUser(tenantB)).containsExactly("evidence-rls-b.jpg");
    }

    @Test
    void platformTenantLifecycleRequestsTableIsolatedUnderAquasenseAppRole() throws Exception {
        platformTenantLifecycleService.requestSuspend(tenantA, "rls-a-requester");
        platformTenantLifecycleService.requestSuspend(tenantB, "rls-b-requester");

        assertThat(countPlatformTenantLifecycleRequestsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countPlatformTenantLifecycleRequestsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countPlatformTenantLifecycleRequestsAsAppUser(null)).isZero();
        assertThat(listPlatformTenantLifecycleRequestActionsAsAppUser(tenantA)).containsExactly("SUSPEND");
        assertThat(listPlatformTenantLifecycleRequestActionsAsAppUser(tenantB)).containsExactly("SUSPEND");
    }

    @Test
    void manualMeterReadingSubmissionsTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID deviceA = registerDeviceReturningId(tenantA, "SN-MMR-A", "mqtt/rls/mmr/a");
        UUID deviceB = registerDeviceReturningId(tenantB, "SN-MMR-B", "mqtt/rls/mmr/b");
        ingestReading(tenantA, "mqtt/rls/mmr/a", "mmr-base-a", 1.0, Instant.parse("2026-01-01T08:00:00Z"));
        ingestReading(tenantB, "mqtt/rls/mmr/b", "mmr-base-b", 1.0, Instant.parse("2026-01-01T08:00:00Z"));
        String uriA = uploadStoredFileReturningUri(tenantA, "mmr-ev-a.jpg");
        String uriB = uploadStoredFileReturningUri(tenantB, "mmr-ev-b.jpg");
        submitManualMeterReading(tenantA, deviceA, uriA, "RLS manual A");
        submitManualMeterReading(tenantB, deviceB, uriB, "RLS manual B");

        assertThat(countManualMeterReadingSubmissionsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countManualMeterReadingSubmissionsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countManualMeterReadingSubmissionsAsAppUser(null)).isZero();
        assertThat(listManualMeterReadingEvidenceNotesAsAppUser(tenantA)).containsExactly("RLS manual A");
        assertThat(listManualMeterReadingEvidenceNotesAsAppUser(tenantB)).containsExactly("RLS manual B");
    }

    @Test
    void telemetryIngestionFailuresTableIsolatedUnderAquasenseAppRole() throws Exception {
        registerDevice(tenantA, "SN-TIF-A", "mqtt/rls/tif/a");
        registerDevice(tenantB, "SN-TIF-B", "mqtt/rls/tif/b");
        recordTelemetryIngestionFailure(tenantA, "mqtt/rls/tif/a", "rls-fail-a");
        recordTelemetryIngestionFailure(tenantB, "mqtt/rls/tif/b", "rls-fail-b");

        assertThat(countTelemetryIngestionFailuresAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countTelemetryIngestionFailuresAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countTelemetryIngestionFailuresAsAppUser(null)).isZero();
        assertThat(listTelemetryIngestionFailureMessageIdsAsAppUser(tenantA)).containsExactly("rls-fail-a");
        assertThat(listTelemetryIngestionFailureMessageIdsAsAppUser(tenantB)).containsExactly("rls-fail-b");
    }

    @Test
    void workOrderFieldEvidenceTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID workOrderA = createWorkOrder(tenantA, tenantALevelId, "EVD-A");
        UUID workOrderB = createWorkOrder(tenantB, tenantBLevelId, "EVD-B");
        recordWorkOrderEvidenceNotes(tenantA, workOrderA, "RLS evidence A");
        recordWorkOrderEvidenceNotes(tenantB, workOrderB, "RLS evidence B");

        assertThat(countWorkOrderFieldEvidenceAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countWorkOrderFieldEvidenceAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countWorkOrderFieldEvidenceAsAppUser(null)).isZero();
        assertThat(listWorkOrderFieldEvidenceNotesAsAppUser(tenantA)).containsExactly("RLS evidence A");
        assertThat(listWorkOrderFieldEvidenceNotesAsAppUser(tenantB)).containsExactly("RLS evidence B");
    }

    @Test
    void paymentStatementBatchesTableIsolatedUnderAquasenseAppRole() throws Exception {
        importPaymentStatementBatch(tenantA, "STMT-RLS-A");
        importPaymentStatementBatch(tenantB, "STMT-RLS-B");

        assertThat(countPaymentStatementBatchesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countPaymentStatementBatchesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countPaymentStatementBatchesAsAppUser(null)).isZero();
        assertThat(listPaymentStatementReferencesAsAppUser(tenantA)).containsExactly("STMT-RLS-A");
        assertThat(listPaymentStatementReferencesAsAppUser(tenantB)).containsExactly("STMT-RLS-B");
    }

    @Test
    void paymentStatementLinesTableIsolatedUnderAquasenseAppRole() throws Exception {
        importPaymentStatementBatch(tenantA, "STMT-LN-A");
        importPaymentStatementBatch(tenantB, "STMT-LN-B");

        assertThat(countPaymentStatementLinesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countPaymentStatementLinesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countPaymentStatementLinesAsAppUser(null)).isZero();
    }

    @Test
    void paymentReconciliationsTableIsolatedUnderAquasenseAppRole() throws Exception {
        createPaymentReconciliation(tenantA, tenantALevelId, "RECON-A", "10.00");
        createPaymentReconciliation(tenantB, tenantBLevelId, "RECON-B", "11.00");

        assertThat(countPaymentReconciliationsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countPaymentReconciliationsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countPaymentReconciliationsAsAppUser(null)).isZero();
        assertThat(listPaymentReconciliationReferencesAsAppUser(tenantA)).containsExactly("STMT-RECON-A");
        assertThat(listPaymentReconciliationReferencesAsAppUser(tenantB)).containsExactly("STMT-RECON-B");
    }

    @Test
    void workOrderEvidencePhotosTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID workOrderA = createWorkOrder(tenantA, tenantALevelId, "PHOTO-A");
        UUID workOrderB = createWorkOrder(tenantB, tenantBLevelId, "PHOTO-B");
        recordWorkOrderEvidenceWithPhoto(tenantA, workOrderA, "RLS photo A");
        recordWorkOrderEvidenceWithPhoto(tenantB, workOrderB, "RLS photo B");

        assertThat(countWorkOrderEvidencePhotosAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countWorkOrderEvidencePhotosAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countWorkOrderEvidencePhotosAsAppUser(null)).isZero();
        assertThat(listWorkOrderEvidencePhotoCaptionsAsAppUser(tenantA)).containsExactly("RLS photo A");
        assertThat(listWorkOrderEvidencePhotoCaptionsAsAppUser(tenantB)).containsExactly("RLS photo B");
    }

    @Test
    void workOrderPartsUsedTableIsolatedUnderAquasenseAppRole() throws Exception {
        recordWorkOrderEvidenceWithPart(tenantA, tenantALevelId, "PARTS-A", "RLS part A");
        recordWorkOrderEvidenceWithPart(tenantB, tenantBLevelId, "PARTS-B", "RLS part B");

        assertThat(countWorkOrderPartsUsedAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countWorkOrderPartsUsedAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countWorkOrderPartsUsedAsAppUser(null)).isZero();
        assertThat(listWorkOrderPartsUsedNotesAsAppUser(tenantA)).containsExactly("RLS part A");
        assertThat(listWorkOrderPartsUsedNotesAsAppUser(tenantB)).containsExactly("RLS part B");
    }

    @Test
    void inventorySerialUnitsTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID orgA = createOrganizationUnit(tenantA, tenantALevelId, "Serial org A", "SRL-A");
        UUID orgB = createOrganizationUnit(tenantB, tenantBLevelId, "Serial org B", "SRL-B");
        receiveSerialUnit(tenantA, orgA, "ITEM-SRL-A", "LOC-SRL-A", "SN-RLS-A");
        receiveSerialUnit(tenantB, orgB, "ITEM-SRL-B", "LOC-SRL-B", "SN-RLS-B");

        assertThat(countInventorySerialUnitsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countInventorySerialUnitsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countInventorySerialUnitsAsAppUser(null)).isZero();
        assertThat(listInventorySerialNumbersAsAppUser(tenantA)).containsExactly("SN-RLS-A");
        assertThat(listInventorySerialNumbersAsAppUser(tenantB)).containsExactly("SN-RLS-B");
    }

    @Test
    void stockBalancesTableIsolatedUnderAquasenseAppRole() throws Exception {
        recordStockReceipt(tenantA, tenantALevelId, "BAL-A", "ITEM-BAL-A", "LOC-BAL-A", "REF-BAL-A");
        recordStockReceipt(tenantB, tenantBLevelId, "BAL-B", "ITEM-BAL-B", "LOC-BAL-B", "REF-BAL-B");

        assertThat(countStockBalancesAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countStockBalancesAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countStockBalancesAsAppUser(null)).isZero();
        assertThat(listStockBalanceQuantitiesAsAppUser(tenantA)).containsExactly("10.0000");
        assertThat(listStockBalanceQuantitiesAsAppUser(tenantB)).containsExactly("10.0000");
    }

    @Test
    void stockCountSessionsAndLinesIsolatedUnderAquasenseAppRole() throws Exception {
        UUID sessionA = createStockCountSessionWithLine(tenantA, tenantALevelId, "CNT-A");
        UUID sessionB = createStockCountSessionWithLine(tenantB, tenantBLevelId, "CNT-B");

        assertThat(countStockCountSessionsAsAppUser(null)).isZero();
        assertThat(countStockCountSessionsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countStockCountSessionsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countStockCountLinesForSessionAsAppUser(null, sessionA)).isZero();
        assertThat(countStockCountLinesForSessionAsAppUser(tenantA, sessionA)).isEqualTo(1);
        assertThat(countStockCountLinesForSessionAsAppUser(tenantB, sessionB)).isEqualTo(1);
        assertThat(countStockCountLinesForSessionAsAppUser(tenantA, sessionB)).isZero();
        assertThat(countStockCountLinesForSessionAsAppUser(tenantB, sessionA)).isZero();
    }

    @Test
    void paymentAllocationsTableIsolatedUnderAquasenseAppRole() throws Exception {
        IssuedInvoice invoiceA = issueInvoice(tenantA, tenantALevelId, "ALLOC-A");
        IssuedInvoice invoiceB = issueInvoice(tenantB, tenantBLevelId, "ALLOC-B");
        recordManualPayment(tenantA, invoiceA, "RCPT-ALLOC-A", "idem-alloc-a");
        recordManualPayment(tenantB, invoiceB, "RCPT-ALLOC-B", "idem-alloc-b");

        assertThat(countPaymentAllocationsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countPaymentAllocationsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countPaymentAllocationsAsAppUser(null)).isZero();
    }

    @Test
    void billingBulkIssuanceJobsTableIsolatedUnderAquasenseAppRole() throws Exception {
        createBulkIssuanceJobRow(tenantA, "A");
        createBulkIssuanceJobRow(tenantB, "B");

        assertThat(countBillingBulkIssuanceJobsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countBillingBulkIssuanceJobsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countBillingBulkIssuanceJobsAsAppUser(null)).isZero();
    }

    @Test
    void billingBulkIssuanceJobResultsTableIsolatedUnderAquasenseAppRole() throws Exception {
        createBulkIssuanceJobWithResults(tenantA, tenantALevelId, "BJR-A");
        createBulkIssuanceJobWithResults(tenantB, tenantBLevelId, "BJR-B");

        assertThat(countBillingBulkIssuanceJobResultsAsAppUser(tenantA)).isGreaterThanOrEqualTo(1);
        assertThat(countBillingBulkIssuanceJobResultsAsAppUser(tenantB)).isGreaterThanOrEqualTo(1);
        assertThat(countBillingBulkIssuanceJobResultsAsAppUser(null)).isZero();
    }

    @Test
    void billingPeriodsTableIsolatedUnderAquasenseAppRole() throws Exception {
        String periodNameA = createBillingPeriod(tenantA, "RLS Period A");
        String periodNameB = createBillingPeriod(tenantB, "RLS Period B");

        assertThat(countBillingPeriodsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countBillingPeriodsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countBillingPeriodsAsAppUser(null)).isZero();
        assertThat(listBillingPeriodNamesAsAppUser(tenantA)).containsExactly(periodNameA);
        assertThat(listBillingPeriodNamesAsAppUser(tenantB)).containsExactly(periodNameB);
    }

    @Test
    @WithMockUser(username = "platform", roles = "PLATFORM_OPERATOR")
    void auditLogsTableIsolatedUnderAquasenseAppRole() throws Exception {
        recordTenantAuditEvent(tenantA);
        recordTenantAuditEvent(tenantB);

        assertThat(countTenantScopedAuditLogsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countTenantScopedAuditLogsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countTenantScopedAuditLogsAsAppUser(null)).isZero();
        assertThat(listTenantAuditActionsAsAppUser(tenantA)).containsExactly("TENANT_SUSPENDED");
        assertThat(listTenantAuditActionsAsAppUser(tenantB)).containsExactly("TENANT_SUSPENDED");
    }

    @Test
    void stockLocationsTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID orgA = createOrganizationUnit(tenantA, tenantALevelId, "Loc Unit A", "LOC-UNIT-A");
        UUID orgB = createOrganizationUnit(tenantB, tenantBLevelId, "Loc Unit B", "LOC-UNIT-B");
        createStockLocation(tenantA, orgA, "LOC-RLS-A", "Warehouse A");
        createStockLocation(tenantB, orgB, "LOC-RLS-B", "Warehouse B");

        assertThat(countStockLocationsAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countStockLocationsAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countStockLocationsAsAppUser(null)).isZero();
        assertThat(listStockLocationCodesAsAppUser(tenantA)).containsExactly("LOC-RLS-A");
        assertThat(listStockLocationCodesAsAppUser(tenantB)).containsExactly("LOC-RLS-B");
    }

    @Test
    void tariffPlansTableIsolatedUnderAquasenseAppRole() throws Exception {
        createTariffPlan(tenantA, "A");
        createTariffPlan(tenantB, "B");

        assertThat(countTariffPlansAsAppUser(tenantA)).isEqualTo(1);
        assertThat(countTariffPlansAsAppUser(tenantB)).isEqualTo(1);
        assertThat(countTariffPlansAsAppUser(null)).isZero();
        assertThat(listTariffPlanCodesAsAppUser(tenantA)).containsExactly("RLS-TAR-A");
        assertThat(listTariffPlanCodesAsAppUser(tenantB)).containsExactly("RLS-TAR-B");
    }

    @Test
    void tariffRulesTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID planA = createTariffPlanReturningId(tenantA, "RULE-A");
        UUID planB = createTariffPlanReturningId(tenantB, "RULE-B");

        assertThat(countTariffRulesForPlanAsAppUser(null, planA)).isZero();
        assertThat(countTariffRulesForPlanAsAppUser(tenantA, planA)).isEqualTo(1);
        assertThat(countTariffRulesForPlanAsAppUser(tenantB, planB)).isEqualTo(1);
        assertThat(countTariffRulesForPlanAsAppUser(tenantA, planB)).isZero();
        assertThat(countTariffRulesForPlanAsAppUser(tenantB, planA)).isZero();
    }

    @Test
    void invoiceItemsTableIsolatedUnderAquasenseAppRole() throws Exception {
        IssuedInvoice invoiceA = issueInvoice(tenantA, tenantALevelId, "ITEM-A");
        IssuedInvoice invoiceB = issueInvoice(tenantB, tenantBLevelId, "ITEM-B");

        assertThat(countInvoiceItemsAsAppUser(null)).isZero();
        assertThat(countInvoiceItemsForInvoiceAsAppUser(tenantA, invoiceA.id())).isEqualTo(2);
        assertThat(countInvoiceItemsForInvoiceAsAppUser(tenantB, invoiceB.id())).isEqualTo(2);
        assertThat(countInvoiceItemsForInvoiceAsAppUser(tenantA, invoiceB.id())).isZero();
        assertThat(countInvoiceItemsForInvoiceAsAppUser(tenantB, invoiceA.id())).isZero();
    }

    @Test
    void customerUserLinksTableIsolatedUnderAquasenseAppRole() throws Exception {
        CustomerConnectionIds idsA = createServiceConnectionReturningIds(tenantA, tenantALevelId, "LINK-A");
        CustomerConnectionIds idsB = createServiceConnectionReturningIds(tenantB, tenantBLevelId, "LINK-B");
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        UUID linkA = createCustomerUserLinkReturningId(tenantA, idsA.customerId(), userA);
        UUID linkB = createCustomerUserLinkReturningId(tenantB, idsB.customerId(), userB);

        assertThat(countCustomerUserLinksAsAppUser(null)).isZero();
        assertThat(countCustomerUserLinkByIdAsAppUser(tenantA, linkA)).isEqualTo(1);
        assertThat(countCustomerUserLinkByIdAsAppUser(tenantB, linkB)).isEqualTo(1);
        assertThat(countCustomerUserLinkByIdAsAppUser(tenantA, linkB)).isZero();
        assertThat(countCustomerUserLinkByIdAsAppUser(tenantB, linkA)).isZero();
    }

    @Test
    void invoiceAdjustmentsTableIsolatedUnderAquasenseAppRole() throws Exception {
        IssuedInvoice invoiceA = issueInvoice(tenantA, tenantALevelId, "ADJ-A");
        IssuedInvoice invoiceB = issueInvoice(tenantB, tenantBLevelId, "ADJ-B");
        UUID adjustmentA = createInvoiceAdjustmentReturningId(tenantA, invoiceA.id());
        UUID adjustmentB = createInvoiceAdjustmentReturningId(tenantB, invoiceB.id());

        assertThat(countInvoiceAdjustmentsAsAppUser(null)).isZero();
        assertThat(countInvoiceAdjustmentByIdAsAppUser(tenantA, adjustmentA)).isEqualTo(1);
        assertThat(countInvoiceAdjustmentByIdAsAppUser(tenantB, adjustmentB)).isEqualTo(1);
        assertThat(countInvoiceAdjustmentByIdAsAppUser(tenantA, adjustmentB)).isZero();
        assertThat(countInvoiceAdjustmentByIdAsAppUser(tenantB, adjustmentA)).isZero();
    }

    @Test
    void financialLedgerEntriesTableIsolatedUnderAquasenseAppRole() throws Exception {
        issueInvoice(tenantA, tenantALevelId, "LED-A");
        issueInvoice(tenantB, tenantBLevelId, "LED-B");

        assertThat(countFinancialLedgerEntriesAsAppUser(tenantA)).isGreaterThanOrEqualTo(1);
        assertThat(countFinancialLedgerEntriesAsAppUser(tenantB)).isGreaterThanOrEqualTo(1);
        assertThat(countFinancialLedgerEntriesAsAppUser(null)).isZero();
    }

    @Test
    void supportTicketStatusHistoryTableIsolatedUnderAquasenseAppRole() throws Exception {
        CustomerConnectionIds idsA = createServiceConnectionReturningIds(tenantA, tenantALevelId, "TKT-A");
        CustomerConnectionIds idsB = createServiceConnectionReturningIds(tenantB, tenantBLevelId, "TKT-B");
        UUID ticketA = createSupportTicketReturningId(tenantA, idsA.customerId(), idsA.connectionId(), "Ticket A");
        UUID ticketB = createSupportTicketReturningId(tenantB, idsB.customerId(), idsB.connectionId(), "Ticket B");
        resolveSupportTicket(tenantA, ticketA);
        resolveSupportTicket(tenantB, ticketB);

        assertThat(countSupportTicketStatusHistoryAsAppUser(tenantA)).isGreaterThanOrEqualTo(1);
        assertThat(countSupportTicketStatusHistoryAsAppUser(tenantB)).isGreaterThanOrEqualTo(1);
        assertThat(countSupportTicketStatusHistoryAsAppUser(null)).isZero();
    }

    @Test
    void rolesTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID roleA = createTenantRoleReturningId(tenantA, "RLS-ROLE-A", "RLS role A");
        UUID roleB = createTenantRoleReturningId(tenantB, "RLS-ROLE-B", "RLS role B");

        assertThat(countRoleByIdAsAppUser(tenantA, roleA)).isEqualTo(1);
        assertThat(countRoleByIdAsAppUser(tenantA, roleB)).isZero();
        assertThat(countRoleByIdAsAppUser(tenantB, roleB)).isEqualTo(1);
        assertThat(countRoleByIdAsAppUser(tenantB, roleA)).isZero();
        assertThat(countRoleByIdAsAppUser(null, roleA)).isZero();
    }

    @Test
    void userRolesTableIsolatedUnderAquasenseAppRole() throws Exception {
        var userA = userIdentityService.findOrCreate("rls-ur-user-a", "rls-ura@example.com", "RLS User A");
        var userB = userIdentityService.findOrCreate("rls-ur-user-b", "rls-urb@example.com", "RLS User B");
        tenantMembershipService.grantMembership(tenantA, userA.getId());
        tenantMembershipService.grantMembership(tenantB, userB.getId());
        UUID roleA = createTenantRoleReturningId(tenantA, "RLS-UR-ROLE-A", "RLS UR role A");
        UUID roleB = createTenantRoleReturningId(tenantB, "RLS-UR-ROLE-B", "RLS UR role B");
        UUID assignmentA = assignUserRoleReturningId(tenantA, userA.getId(), roleA);
        UUID assignmentB = assignUserRoleReturningId(tenantB, userB.getId(), roleB);

        assertThat(countUserRoleByIdAsAppUser(tenantA, assignmentA)).isEqualTo(1);
        assertThat(countUserRoleByIdAsAppUser(tenantA, assignmentB)).isZero();
        assertThat(countUserRoleByIdAsAppUser(tenantB, assignmentB)).isEqualTo(1);
        assertThat(countUserRoleByIdAsAppUser(null, assignmentA)).isZero();
    }

    @Test
    void permissionsCatalogReadableUnderAquasenseAppRoleWithoutTenantIsolation() throws Exception {
        int countWithTenantA = countPermissionsAsAppUser(tenantA);
        int countWithTenantB = countPermissionsAsAppUser(tenantB);
        int countWithoutTenant = countPermissionsAsAppUser(null);

        assertThat(countWithTenantA).isGreaterThanOrEqualTo(8);
        assertThat(countWithTenantB).isEqualTo(countWithTenantA);
        assertThat(countWithoutTenant).isEqualTo(countWithTenantA);
        assertThat(permissionCodeExistsAsAppUser(tenantA, "organization.read")).isTrue();
        assertThat(permissionCodeExistsAsAppUser(tenantB, "role.manage")).isTrue();
    }

    @Test
    void tenantMembershipsTableIsolatedUnderAquasenseAppRole() throws Exception {
        var userA = userIdentityService.findOrCreate("rls-mem-user-a", "rls-mema@example.com", "RLS Mem A");
        var userB = userIdentityService.findOrCreate("rls-mem-user-b", "rls-memb@example.com", "RLS Mem B");
        UUID membershipA = tenantMembershipService.grantMembership(tenantA, userA.getId()).getId();
        UUID membershipB = tenantMembershipService.grantMembership(tenantB, userB.getId()).getId();

        assertThat(countTenantMembershipByIdAsAppUser(tenantA, membershipA)).isEqualTo(1);
        assertThat(countTenantMembershipByIdAsAppUser(tenantA, membershipB)).isZero();
        assertThat(countTenantMembershipByIdAsAppUser(tenantB, membershipB)).isEqualTo(1);
        assertThat(countTenantMembershipByIdAsAppUser(null, membershipA)).isZero();
    }

    @Test
    void rolePermissionsTableIsolatedUnderAquasenseAppRole() throws Exception {
        UUID roleA = createTenantRoleReturningId(tenantA, "RLS-RP-A", "RLS RP A");
        UUID roleB = createTenantRoleReturningId(tenantB, "RLS-RP-B", "RLS RP B");
        replaceRolePermissions(tenantA, roleA, List.of("organization.read"));
        replaceRolePermissions(tenantB, roleB, List.of("organization.read"));

        assertThat(countRolePermissionsForRoleAsAppUser(tenantA, roleA)).isGreaterThanOrEqualTo(1);
        assertThat(countRolePermissionsForRoleAsAppUser(tenantA, roleB)).isZero();
        assertThat(countRolePermissionsForRoleAsAppUser(tenantB, roleB)).isGreaterThanOrEqualTo(1);
        assertThat(countRolePermissionsForRoleAsAppUser(null, roleA)).isZero();
    }

    @Test
    void supportTicketSequencesTableIsolatedUnderAquasenseAppRole() throws Exception {
        CustomerConnectionIds idsA = createServiceConnectionReturningIds(tenantA, tenantALevelId, "SEQ-A");
        CustomerConnectionIds idsB = createServiceConnectionReturningIds(tenantB, tenantBLevelId, "SEQ-B");
        createSupportTicketReturningId(tenantA, idsA.customerId(), idsA.connectionId(), "Sequence A");
        createSupportTicketReturningId(tenantB, idsB.customerId(), idsB.connectionId(), "Sequence B");

        assertThat(countSupportTicketSequenceRowAsAppUser(tenantA, tenantA)).isEqualTo(1);
        assertThat(countSupportTicketSequenceRowAsAppUser(tenantA, tenantB)).isZero();
        assertThat(countSupportTicketSequenceRowAsAppUser(tenantB, tenantB)).isEqualTo(1);
        assertThat(countSupportTicketSequenceRowAsAppUser(null, tenantA)).isZero();
    }

    @Test
    void supportTicketLinksTableIsolatedUnderAquasenseAppRole() throws Exception {
        CustomerConnectionIds idsA = createServiceConnectionReturningIds(tenantA, tenantALevelId, "LNK-A");
        CustomerConnectionIds idsB = createServiceConnectionReturningIds(tenantB, tenantBLevelId, "LNK-B");
        UUID deviceA = registerDeviceReturningId(tenantA, "SN-LNK-A", "mqtt/rls/lnk/a");
        UUID deviceB = registerDeviceReturningId(tenantB, "SN-LNK-B", "mqtt/rls/lnk/b");
        installDeviceReturningId(tenantA, deviceA, idsA.connectionId());
        installDeviceReturningId(tenantB, deviceB, idsB.connectionId());
        UUID ticketA = createSupportTicketReturningId(tenantA, idsA.customerId(), idsA.connectionId(), "Link A");
        UUID ticketB = createSupportTicketReturningId(tenantB, idsB.customerId(), idsB.connectionId(), "Link B");
        UUID linkA = createSupportTicketLinkReturningId(tenantA, ticketA, "DEVICE", deviceA);
        UUID linkB = createSupportTicketLinkReturningId(tenantB, ticketB, "DEVICE", deviceB);

        assertThat(countSupportTicketLinksAsAppUser(null)).isZero();
        assertThat(countSupportTicketLinkByIdAsAppUser(tenantA, linkA)).isEqualTo(1);
        assertThat(countSupportTicketLinkByIdAsAppUser(tenantB, linkB)).isEqualTo(1);
        assertThat(countSupportTicketLinkByIdAsAppUser(tenantA, linkB)).isZero();
        assertThat(countSupportTicketLinkByIdAsAppUser(tenantB, linkA)).isZero();
    }

    private record CustomerConnectionIds(UUID customerId, UUID connectionId) {}

    private record IssuedInvoice(UUID id, UUID customerId, String invoiceNumber, String totalAmount) {}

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

    private int countCustomerAccountOwnershipHistoryAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM customer_account_ownership_history")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countServiceConnectionOrgAssignmentHistoryAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM service_connection_organization_assignment_history")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countServiceConnectionAreaAssignmentHistoryAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM service_connection_service_area_assignment_history")) {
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

    private int countConnStatusHistoryForConnectionAsAppUser(UUID tenantId, UUID connectionId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT count(*) FROM service_connection_status_history WHERE connection_id = ?")) {
                ps.setObject(1, connectionId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private void enableConnectionStatusChangesRequireApproval(UUID tenantId) throws Exception {
        mockMvc.perform(patch("/api/v1/tenant/settings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "settings": {
                                    "general": {
                                      "connectionStatusChangesRequireApproval": true
                                    }
                                  }
                                }
                                """))
                .andExpect(status().isOk());
    }

    private void submitPendingConnectionStatusChange(UUID tenantId, UUID connectionId) throws Exception {
        mockMvc.perform(patch("/api/v1/service-connections/{id}", connectionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SUSPENDED","notes":"RLS pending status change"}
                                """))
                .andExpect(status().isOk());
    }

    private int countConnectionStatusChangeRequestsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM service_connection_status_change_requests")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listConnectionStatusChangeRequestToStatusesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> statuses = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery(
                            "SELECT to_status FROM service_connection_status_change_requests ORDER BY to_status")) {
                while (rs.next()) {
                    statuses.add(rs.getString(1));
                }
            }
            return statuses;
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
        registerDeviceReturningId(tenantId, serialNumber, externalDeviceId);
    }

    private UUID registerDeviceReturningId(UUID tenantId, String serialNumber, String externalDeviceId)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/devices")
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
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void provisionDeviceCredential(UUID tenantId, UUID deviceId) throws Exception {
        mockMvc.perform(post("/api/v1/devices/{deviceId}/credentials", deviceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isCreated());
    }

    private int countDeviceCredentialsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM device_credentials")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private UUID installDeviceReturningId(UUID tenantId, UUID deviceId, UUID serviceConnectionId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceId": "%s",
                                  "serviceConnectionId": "%s"
                                }
                                """
                                .formatted(deviceId, serviceConnectionId)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private int countDeviceInstallationsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM device_installations")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countDeviceInstallationByIdAsAppUser(UUID tenantId, UUID installationId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM device_installations WHERE id = ?")) {
                ps.setObject(1, installationId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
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

    private int countMeterReadingsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM meter_readings")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listMeterReadingMessageIdsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> messageIds = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT message_id FROM meter_readings ORDER BY message_id")) {
                while (rs.next()) {
                    messageIds.add(rs.getString(1));
                }
            }
            return messageIds;
        }
    }

    private int countPaymentTransactionsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM payment_transactions")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listPaymentProviderReferencesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> references = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT provider_reference FROM payment_transactions ORDER BY provider_reference")) {
                while (rs.next()) {
                    references.add(rs.getString(1));
                }
            }
            return references;
        }
    }

    private int countInvoicesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM invoices")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listInvoiceNumbersAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> numbers = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT invoice_number FROM invoices ORDER BY invoice_number")) {
                while (rs.next()) {
                    numbers.add(rs.getString(1));
                }
            }
            return numbers;
        }
    }

    private int countBillingInvoiceSequencesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM billing_invoice_sequences")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private long billingInvoiceSequenceNextValueAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT next_value FROM billing_invoice_sequences")) {
                rs.next();
                return rs.getLong(1);
            }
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

    private UUID createPreventiveMaintenanceSchedule(UUID tenantId, UUID levelId, String title)
            throws Exception {
        CustomerConnectionIds connectionIds = createServiceConnectionReturningIds(tenantId, levelId, title);
        UUID orgUnitId = createOrganizationUnit(tenantId, levelId, "Prev org " + title, "PREV-ORG-" + title);
        MvcResult result = mockMvc.perform(post("/api/v1/maintenance/preventive-schedules")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "serviceConnectionId": "%s",
                                  "organizationUnitId": "%s",
                                  "title": "%s",
                                  "intervalDays": 30,
                                  "firstDueAt": "%s"
                                }
                                """
                                .formatted(
                                        connectionIds.connectionId(),
                                        orgUnitId,
                                        title,
                                        java.time.Instant.now().plus(30, java.time.temporal.ChronoUnit.DAYS))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createMaintenanceRequest(UUID tenantId, UUID levelId, String tag) throws Exception {
        CustomerConnectionIds connectionIds = createServiceConnectionReturningIds(tenantId, levelId, "MR-" + tag);
        MvcResult result = mockMvc.perform(post("/api/v1/maintenance/requests")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "serviceConnectionId": "%s",
                                  "issueType": "LEAK",
                                  "description": "RLS maintenance %s",
                                  "priority": "NORMAL"
                                }
                                """
                                .formatted(connectionIds.connectionId(), tag)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createWorkOrder(UUID tenantId, UUID levelId, String tag) throws Exception {
        UUID requestId = createMaintenanceRequest(tenantId, levelId, tag);
        MvcResult result = mockMvc.perform(post("/api/v1/maintenance/work-orders")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "maintenanceRequestId": "%s",
                                  "notes": "RLS work order %s"
                                }
                                """
                                .formatted(requestId, tag)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createStockCountSessionWithLine(UUID tenantId, UUID levelId, String tag) throws Exception {
        UUID orgUnitId = createOrganizationUnit(tenantId, levelId, "Count store " + tag, "STORE-" + tag);
        UUID locationId = createStockLocation(tenantId, orgUnitId, "LOC-" + tag, "Loc " + tag);
        UUID itemId = registerInventoryItemReturningId(tenantId, "ITEM-" + tag);
        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 10,
                                  "referenceNumber": "REF-%s"
                                }
                                """
                                .formatted(itemId, locationId, tag)))
                .andExpect(status().isCreated());

        MvcResult session = mockMvc.perform(post("/api/v1/inventory/stock-counts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"stockLocationId": "%s"}
                                """
                                .formatted(locationId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID sessionId = UUID.fromString(
                objectMapper.readTree(session.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/inventory/stock-counts/{id}/lines", sessionId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inventoryItemId": "%s",
                                  "countedQuantity": 9
                                }
                                """
                                .formatted(itemId)))
                .andExpect(status().isCreated());
        return sessionId;
    }

    private int countStockCountSessionsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM stock_count_sessions")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countStockCountLinesForSessionAsAppUser(UUID tenantId, UUID sessionId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT count(*) FROM stock_count_lines WHERE session_id = ?")) {
                ps.setObject(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private void recordStockReceipt(
            UUID tenantId,
            UUID levelId,
            String storeTag,
            String itemCode,
            String locationCode,
            String referenceNumber)
            throws Exception {
        UUID orgUnitId = createOrganizationUnit(tenantId, levelId, "Store " + storeTag, "STORE-" + storeTag);
        UUID locationId = createStockLocation(tenantId, orgUnitId, locationCode, "Loc " + storeTag);
        UUID itemId = registerInventoryItemReturningId(tenantId, itemCode);
        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 10,
                                  "referenceNumber": "%s"
                                }
                                """
                                .formatted(itemId, locationId, referenceNumber)))
                .andExpect(status().isCreated());
    }

    private UUID createStockLocation(UUID tenantId, UUID orgUnitId, String code, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/locations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "name": "%s",
                                  "code": "%s"
                                }
                                """
                                .formatted(orgUnitId, name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID registerInventoryItemReturningId(UUID tenantId, String itemCode) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemCode": "%s",
                                  "name": "RLS item %s",
                                  "category": "METER",
                                  "unitOfMeasure": "EACH",
                                  "tracksSerial": false,
                                  "minimumStock": 0
                                }
                                """
                                .formatted(itemCode, itemCode)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID registerSerialTrackingItemReturningId(UUID tenantId, String itemCode) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemCode": "%s",
                                  "name": "RLS serial item %s",
                                  "category": "METER",
                                  "unitOfMeasure": "EACH",
                                  "tracksSerial": true,
                                  "minimumStock": 0
                                }
                                """
                                .formatted(itemCode, itemCode)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void receiveSerialUnit(
            UUID tenantId, UUID orgUnitId, String itemCode, String locationCode, String serialNumber)
            throws Exception {
        UUID locationId = createStockLocation(tenantId, orgUnitId, locationCode, "Loc " + locationCode);
        UUID itemId = registerSerialTrackingItemReturningId(tenantId, itemCode);
        mockMvc.perform(post("/api/v1/inventory/serials")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "serialNumber": "%s",
                                  "referenceNumber": "GRN-%s"
                                }
                                """
                                .formatted(itemId, locationId, serialNumber, serialNumber)))
                .andExpect(status().isCreated());
    }

    private int countInventorySerialUnitsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM inventory_serial_units")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listInventorySerialNumbersAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> serials = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT serial_number FROM inventory_serial_units ORDER BY serial_number")) {
                while (rs.next()) {
                    serials.add(rs.getString(1));
                }
            }
            return serials;
        }
    }

    private void createServiceBoundary(UUID tenantId, UUID organizationUnitId, String name) throws Exception {
        mockMvc.perform(post("/api/v1/gis/service-boundaries")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "name": "%s",
                                  "boundaryGeojson": {
                                    "type": "Polygon",
                                    "coordinates": [[[38.74,9.03],[38.75,9.03],[38.75,9.04],[38.74,9.04],[38.74,9.03]]]
                                  }
                                }
                                """
                                .formatted(organizationUnitId, name)))
                .andExpect(status().isCreated());
    }

    private int countServiceBoundariesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM service_boundaries")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listServiceBoundaryNamesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> names = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT name FROM service_boundaries ORDER BY name")) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
            }
            return names;
        }
    }

    private void createGeographicAsset(UUID tenantId, UUID levelId, String unitCode, String assetName) throws Exception {
        createGeographicAssetReturningId(tenantId, levelId, unitCode, assetName);
    }

    private UUID createGeographicAssetReturningId(
            UUID tenantId, UUID levelId, String unitCode, String assetName) throws Exception {
        UUID orgUnitId = createOrganizationUnit(tenantId, levelId, "GIS " + unitCode, unitCode);
        MvcResult result = mockMvc.perform(post("/api/v1/gis/assets")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "assetType": "METER",
                                  "name": "%s",
                                  "geometryType": "POINT",
                                  "latitude": 9.03,
                                  "longitude": 38.75,
                                  "locationSource": "GPS",
                                  "accuracyMeters": 5.0
                                }
                                """
                                .formatted(orgUnitId, assetName)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void patchGeographicAssetLocation(UUID tenantId, UUID assetId) throws Exception {
        mockMvc.perform(patch("/api/v1/gis/assets/{id}/location", assetId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "latitude": 9.031,
                                  "longitude": 38.751,
                                  "locationSource": "FIELD_SURVEY",
                                  "accuracyMeters": 3.0,
                                  "changeKind": "UPDATE",
                                  "notes": "RLS location history"
                                }
                                """))
                .andExpect(status().isOk());
    }

    private int countGeographicAssetLocationHistoryForAssetAsAppUser(UUID tenantId, UUID geographicAssetId)
            throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT count(*) FROM geographic_asset_location_history WHERE geographic_asset_id = ?")) {
                ps.setObject(1, geographicAssetId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countStockMovementsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM stock_movements")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listStockMovementReferencesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> refs = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT reference_number FROM stock_movements ORDER BY reference_number")) {
                while (rs.next()) {
                    refs.add(rs.getString(1));
                }
            }
            return refs;
        }
    }

    private int countGeographicAssetsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM geographic_assets")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listGeographicAssetNamesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> names = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT name FROM geographic_assets ORDER BY name")) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
            }
            return names;
        }
    }

    private void uploadStoredFile(UUID tenantId, String filename) throws Exception {
        uploadStoredFileReturningUri(tenantId, filename);
    }

    private String uploadStoredFileReturningUri(UUID tenantId, String filename) throws Exception {
        byte[] jpeg = new byte[16];
        jpeg[0] = (byte) 0xff;
        jpeg[1] = (byte) 0xd8;
        jpeg[2] = (byte) 0xff;
        jpeg[3] = (byte) 0xdb;
        MockMultipartFile file = new MockMultipartFile("file", filename, "image/jpeg", jpeg);
        MvcResult result = mockMvc.perform(multipart("/api/v1/files")
                        .file(file)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("storageUri").asText();
    }

    private void submitManualMeterReading(UUID tenantId, UUID deviceId, String evidenceUri, String evidenceNotes)
            throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/manual-readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceId": "%s",
                                  "readingValue": 2.0,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-01-02T10:00:00Z",
                                  "evidenceStorageUri": "%s",
                                  "evidenceNotes": "%s"
                                }
                                """
                                .formatted(deviceId, evidenceUri, evidenceNotes)))
                .andExpect(status().isCreated());
    }

    private int countManualMeterReadingSubmissionsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM manual_meter_reading_submissions")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listManualMeterReadingEvidenceNotesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> notes = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery(
                            "SELECT evidence_notes FROM manual_meter_reading_submissions ORDER BY evidence_notes")) {
                while (rs.next()) {
                    notes.add(rs.getString(1));
                }
            }
            return notes;
        }
    }

    private int countPlatformTenantLifecycleRequestsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM platform_tenant_lifecycle_requests")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listPlatformTenantLifecycleRequestActionsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> actions = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT action FROM platform_tenant_lifecycle_requests ORDER BY action")) {
                while (rs.next()) {
                    actions.add(rs.getString(1));
                }
            }
            return actions;
        }
    }

    private void recordTelemetryIngestionFailure(UUID tenantId, String externalDeviceId, String messageId)
            throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "%s",
                                  "readingValue": -1,
                                  "readingUnit": "m3",
                                  "measuredAt": "2026-01-02T10:00:00Z"
                                }
                                """
                                .formatted(externalDeviceId, messageId)))
                .andExpect(status().isBadRequest());
    }

    private int countTelemetryIngestionFailuresAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM telemetry_ingestion_failures")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listTelemetryIngestionFailureMessageIdsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> ids = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery(
                            "SELECT message_id FROM telemetry_ingestion_failures ORDER BY message_id")) {
                while (rs.next()) {
                    ids.add(rs.getString(1));
                }
            }
            return ids;
        }
    }

    private int countStoredFilesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM stored_files")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listStoredFileNamesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> names = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT original_filename FROM stored_files ORDER BY original_filename")) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
            }
            return names;
        }
    }

    private int countStockBalancesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM stock_balances")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listStockBalanceQuantitiesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> quantities = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery(
                            "SELECT quantity_on_hand::text FROM stock_balances ORDER BY quantity_on_hand, inventory_item_id")) {
                while (rs.next()) {
                    quantities.add(rs.getString(1));
                }
            }
            return quantities;
        }
    }

    private void createBulkIssuanceJobRow(UUID tenantId, String tag) throws Exception {
        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bulk job period %s",
                                  "startDate": "2026-09-01",
                                  "endDate": "2026-09-30"
                                }
                                """
                                .formatted(tag)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID periodId = UUID.fromString(objectMapper
                .readTree(period.getResponse().getContentAsString())
                .get("id")
                .asText());
        UUID planId = createTariffPlanReturningId(tenantId, "BULKJOB-" + tag);
        mockMvc.perform(post("/api/v1/billing/bulk-issuance-jobs")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tariffPlanId": "%s",
                                  "billingPeriodId": "%s",
                                  "pageSize": 10,
                                  "maxConnections": 1,
                                  "asyncJob": true
                                }
                                """
                                .formatted(planId, periodId)))
                .andExpect(status().isCreated());
    }

    private int countBillingBulkIssuanceJobsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM billing_bulk_issuance_jobs")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countBillingBulkIssuanceJobResultsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM billing_bulk_issuance_job_results")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private void createBulkIssuanceJobWithResults(UUID tenantId, UUID levelId, String tag) throws Exception {
        CustomerConnectionIds connectionIds = createServiceConnectionReturningIds(tenantId, levelId, "BULK-" + tag);
        String externalDeviceId = "mqtt/rls/bulk/" + tag.toLowerCase();
        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-BULK-%s",
                                  "externalDeviceId": "%s"
                                }
                                """
                                .formatted(SEED_DEVICE_MODEL_ID, tag, externalDeviceId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID deviceId = UUID.fromString(
                objectMapper.readTree(device.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceId": "%s",
                                  "serviceConnectionId": "%s"
                                }
                                """
                                .formatted(deviceId, connectionIds.connectionId())))
                .andExpect(status().isCreated());

        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bulk RLS Period %s",
                                  "startDate": "2026-11-01",
                                  "endDate": "2026-11-30"
                                }
                                """
                                .formatted(tag)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID billingPeriodId = UUID.fromString(
                objectMapper.readTree(period.getResponse().getContentAsString()).get("id").asText());

        UUID tariffPlanId = createTariffPlanReturningId(tenantId, "BULK-" + tag);

        ingestReading(tenantId, externalDeviceId, "bulk-" + tag + "-1", 3, Instant.parse("2026-11-01T10:00:00Z"));
        ingestReading(tenantId, externalDeviceId, "bulk-" + tag + "-2", 7, Instant.parse("2026-11-20T10:00:00Z"));

        mockMvc.perform(post("/api/v1/billing/bulk-issuance-jobs")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tariffPlanId": "%s",
                                  "billingPeriodId": "%s",
                                  "pageSize": 50,
                                  "maxConnections": 100
                                }
                                """
                                .formatted(tariffPlanId, billingPeriodId)))
                .andExpect(status().isCreated());
    }

    private String createBillingPeriod(UUID tenantId, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "startDate": "2026-08-01",
                                  "endDate": "2026-08-31"
                                }
                                """
                                .formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("name").asText();
    }

    private int countBillingPeriodsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM billing_periods")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listBillingPeriodNamesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> names = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT name FROM billing_periods ORDER BY name")) {
                while (rs.next()) {
                    names.add(rs.getString(1));
                }
            }
            return names;
        }
    }

    private int countPaymentAllocationsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM payment_allocations")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private void recordTenantAuditEvent(UUID tenantId) throws Exception {
        mockMvc.perform(post("/api/v1/platform/tenants/{id}/suspend", tenantId).with(csrf()))
                .andExpect(status().isOk());
    }

    private int countTenantScopedAuditLogsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM audit_logs WHERE tenant_id IS NOT NULL")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listTenantAuditActionsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> actions = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery(
                            "SELECT action FROM audit_logs WHERE tenant_id IS NOT NULL ORDER BY action, created_at")) {
                while (rs.next()) {
                    actions.add(rs.getString(1));
                }
            }
            return actions;
        }
    }

    private int countStockLocationsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM stock_locations")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listStockLocationCodesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> codes = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT code FROM stock_locations ORDER BY code")) {
                while (rs.next()) {
                    codes.add(rs.getString(1));
                }
            }
            return codes;
        }
    }

    private void registerInventoryItem(UUID tenantId, String itemCode) throws Exception {
        mockMvc.perform(post("/api/v1/inventory/items")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "itemCode": "%s",
                                  "name": "RLS item %s",
                                  "category": "METER",
                                  "unitOfMeasure": "EACH",
                                  "tracksSerial": false,
                                  "minimumStock": 0
                                }
                                """
                                .formatted(itemCode, itemCode)))
                .andExpect(status().isCreated());
    }

    private int countWorkOrdersAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM work_orders")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<UUID> listWorkOrderIdsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<UUID> ids = new ArrayList<>();
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT id FROM work_orders ORDER BY id")) {
                while (rs.next()) {
                    ids.add(rs.getObject("id", UUID.class));
                }
            }
            return ids;
        }
    }

    private int countWorkOrderStatusHistoryForOrderAsAppUser(UUID tenantId, UUID workOrderId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT count(*) FROM work_order_status_history WHERE work_order_id = ?")) {
                ps.setObject(1, workOrderId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countMaintenanceRequestsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM maintenance_requests")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<UUID> listMaintenanceRequestIdsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<UUID> ids = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT id FROM maintenance_requests ORDER BY id")) {
                while (rs.next()) {
                    ids.add(rs.getObject("id", UUID.class));
                }
            }
            return ids;
        }
    }

    private int countPreventiveMaintenanceSchedulesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM preventive_maintenance_schedules")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<UUID> listPreventiveMaintenanceScheduleIdsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<UUID> ids = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT id FROM preventive_maintenance_schedules ORDER BY id")) {
                while (rs.next()) {
                    ids.add(rs.getObject("id", UUID.class));
                }
            }
            return ids;
        }
    }

    private int countInventoryItemsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM inventory_items")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listInventoryItemCodesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> codes = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT item_code FROM inventory_items ORDER BY item_code")) {
                while (rs.next()) {
                    codes.add(rs.getString(1));
                }
            }
            return codes;
        }
    }

    private UUID createAlertReturningId(UUID tenantId, UUID organizationUnitId, String dedupeKey)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/alerts")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizationUnitId": "%s",
                                  "alertType": "HIGH_CONSUMPTION",
                                  "severity": "LOW",
                                  "dedupeKey": "%s",
                                  "title": "RLS alert %s",
                                  "description": "RLS isolation test"
                                }
                                """
                                .formatted(organizationUnitId, dedupeKey, dedupeKey)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void createAlert(UUID tenantId, UUID organizationUnitId, String dedupeKey) throws Exception {
        createAlertReturningId(tenantId, organizationUnitId, dedupeKey);
    }

    private void acknowledgeAlert(UUID tenantId, UUID alertId) throws Exception {
        mockMvc.perform(post("/api/v1/alerts/{id}/acknowledge", alertId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"RLS isolation test\"}"))
                .andExpect(status().isOk());
    }

    private int countAlertHistoryForAlertAsAppUser(UUID tenantId, UUID alertId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM alert_history WHERE alert_id = ?")) {
                ps.setObject(1, alertId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countAlertsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM alerts")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listAlertDedupeKeysAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> keys = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT dedupe_key FROM alerts ORDER BY dedupe_key")) {
                while (rs.next()) {
                    keys.add(rs.getString(1));
                }
            }
            return keys;
        }
    }

    private void createTariffPlan(UUID tenantId, String tag) throws Exception {
        createTariffPlanReturningId(tenantId, tag);
    }

    private UUID createTariffPlanReturningId(UUID tenantId, String tag) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "RLS Tariff %s",
                                  "code": "RLS-TAR-%s",
                                  "effectiveFrom": "2026-01-01T00:00:00Z",
                                  "unitPrice": 5.00,
                                  "fixedCharge": 1.00
                                }
                                """
                                .formatted(tag, tag)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());
    }

    private int countTariffRulesForPlanAsAppUser(UUID tenantId, UUID tariffPlanId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT count(*) FROM tariff_rules WHERE tariff_plan_id = ?")) {
                ps.setObject(1, tariffPlanId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countInvoiceItemsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM invoice_items")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countInvoiceItemsForInvoiceAsAppUser(UUID tenantId, UUID invoiceId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM invoice_items WHERE invoice_id = ?")) {
                ps.setObject(1, invoiceId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private UUID createCustomerUserLinkReturningId(UUID tenantId, UUID customerId, UUID userId)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/customers/{id}/user-links", customerId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId": "%s"}
                                """.formatted(userId)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private int countCustomerUserLinksAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM customer_user_links")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countCustomerUserLinkByIdAsAppUser(UUID tenantId, UUID linkId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM customer_user_links WHERE id = ?")) {
                ps.setObject(1, linkId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private UUID createInvoiceAdjustmentReturningId(UUID tenantId, UUID invoiceId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/billing/invoices/{id}/adjustments", invoiceId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "adjustmentType": "CREDIT",
                                  "amount": 1.00,
                                  "reason": "RLS isolation test"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private int countInvoiceAdjustmentsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM invoice_adjustments")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countInvoiceAdjustmentByIdAsAppUser(UUID tenantId, UUID adjustmentId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM invoice_adjustments WHERE id = ?")) {
                ps.setObject(1, adjustmentId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countTariffPlansAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM tariff_plans")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listTariffPlanCodesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> codes = new ArrayList<>();
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT code FROM tariff_plans ORDER BY code")) {
                while (rs.next()) {
                    codes.add(rs.getString(1));
                }
            }
            return codes;
        }
    }

    private int countFinancialLedgerEntriesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM financial_ledger_entries")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private UUID createSupportTicketReturningId(
            UUID tenantId, UUID customerId, UUID connectionId, String subject) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/support/tickets")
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
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void resolveSupportTicket(UUID tenantId, UUID ticketId) throws Exception {
        mockMvc.perform(patch("/api/v1/support/tickets/{id}/status", ticketId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "RESOLVED", "notes": "RLS isolation test"}
                                """))
                .andExpect(status().isOk());
    }

    private int countSupportTicketStatusHistoryAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM support_ticket_status_history")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private UUID createSupportTicketLinkReturningId(
            UUID tenantId, UUID ticketId, String linkType, UUID linkedEntityId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/support/tickets/{id}/links", ticketId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"linkType": "%s", "linkedEntityId": "%s"}
                                """
                                .formatted(linkType, linkedEntityId)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private int countSupportTicketLinksAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM support_ticket_links")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countSupportTicketLinkByIdAsAppUser(UUID tenantId, UUID linkId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM support_ticket_links WHERE id = ?")) {
                ps.setObject(1, linkId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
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

    /**
     * Issues one invoice per tenant via public APIs (billing path) for RLS verification.
     *
     * @return issued {@code invoice_number}
     */
    private UUID recordManualPaymentReturningId(
            UUID tenantId, IssuedInvoice invoice, String providerReference, String idempotencyKey)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "amount": %s,
                                  "providerReference": "%s",
                                  "idempotencyKey": "%s",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "allocatedAmount": %s
                                    }
                                  ]
                                }
                                """
                                .formatted(
                                        invoice.customerId(),
                                        invoice.totalAmount(),
                                        providerReference,
                                        idempotencyKey,
                                        invoice.id(),
                                        invoice.totalAmount())))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void recordManualPayment(UUID tenantId, IssuedInvoice invoice, String providerReference, String idempotencyKey)
            throws Exception {
        recordManualPaymentReturningId(tenantId, invoice, providerReference, idempotencyKey);
    }

    private UUID createPaymentRefundReturningId(
            UUID tenantId, UUID paymentId, UUID invoiceId, String amount, String idempotencyKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/payments/{id}/refunds", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": %s,
                                  "reason": "RLS isolation test",
                                  "idempotencyKey": "%s",
                                  "allocations": [
                                    {
                                      "invoiceId": "%s",
                                      "reversedAmount": %s
                                    }
                                  ]
                                }
                                """
                                .formatted(amount, idempotencyKey, invoiceId, amount)))
                .andExpect(status().isOk())
                .andReturn();
        var body = objectMapper.readTree(result.getResponse().getContentAsString());
        return UUID.fromString(body.get("refunds").get(0).get("id").asText());
    }

    private int countPaymentRefundsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM payment_refunds")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countPaymentRefundByIdAsAppUser(UUID tenantId, UUID refundId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM payment_refunds WHERE id = ?")) {
                ps.setObject(1, refundId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countPaymentRefundAllocationsForRefundAsAppUser(UUID tenantId, UUID refundId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT count(*) FROM payment_refund_allocations WHERE payment_refund_id = ?")) {
                ps.setObject(1, refundId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private IssuedInvoice issueInvoice(UUID tenantId, UUID levelId, String tag) throws Exception {
        CustomerConnectionIds connectionIds = createServiceConnectionReturningIds(tenantId, levelId, "INV-" + tag);
        String externalDeviceId = "mqtt/rls/inv/" + tag.toLowerCase();
        MvcResult device = mockMvc.perform(post("/api/v1/devices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceModelId": "%s",
                                  "serialNumber": "SN-INV-%s",
                                  "externalDeviceId": "%s"
                                }
                                """
                                .formatted(SEED_DEVICE_MODEL_ID, tag, externalDeviceId)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID deviceId = UUID.fromString(
                objectMapper.readTree(device.getResponse().getContentAsString()).get("id").asText());

        mockMvc.perform(post("/api/v1/device-installations")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "deviceId": "%s",
                                  "serviceConnectionId": "%s"
                                }
                                """
                                .formatted(deviceId, connectionIds.connectionId())))
                .andExpect(status().isCreated());

        MvcResult period = mockMvc.perform(post("/api/v1/billing-periods")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "RLS Period %s",
                                  "startDate": "2026-06-01",
                                  "endDate": "2026-06-30"
                                }
                                """
                                .formatted(tag)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID billingPeriodId = UUID.fromString(
                objectMapper.readTree(period.getResponse().getContentAsString()).get("id").asText());

        MvcResult tariff = mockMvc.perform(post("/api/v1/tariff-plans")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "RLS Flat %s",
                                  "code": "RLS-%s",
                                  "effectiveFrom": "2026-01-01T00:00:00Z",
                                  "unitPrice": 10.00,
                                  "fixedCharge": 2.00
                                }
                                """
                                .formatted(tag, tag)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID tariffPlanId = UUID.fromString(objectMapper
                .readTree(tariff.getResponse().getContentAsString())
                .get("plan")
                .get("id")
                .asText());

        ingestReading(tenantId, externalDeviceId, "rls-" + tag + "-1", 10, Instant.parse("2026-06-01T10:00:00Z"));
        ingestReading(tenantId, externalDeviceId, "rls-" + tag + "-2", 14, Instant.parse("2026-06-20T10:00:00Z"));

        MvcResult issued = mockMvc.perform(post("/api/v1/billing/invoices")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "tariffPlanId": "%s",
                                  "billingPeriodId": "%s",
                                  "serviceConnectionId": "%s"
                                }
                                """
                                .formatted(tariffPlanId, billingPeriodId, connectionIds.connectionId())))
                .andExpect(status().isCreated())
                .andReturn();
        var body = objectMapper.readTree(issued.getResponse().getContentAsString());
        return new IssuedInvoice(
                UUID.fromString(body.get("id").asText()),
                connectionIds.customerId(),
                body.get("invoiceNumber").asText(),
                body.get("totalAmount").asText());
    }

    private void ingestReading(
            UUID tenantId, String externalDeviceId, String messageId, double value, Instant measuredAt)
            throws Exception {
        ingestReadingReturningId(tenantId, externalDeviceId, messageId, value, measuredAt);
    }

    private UUID ingestReadingReturningId(
            UUID tenantId, String externalDeviceId, String messageId, double value, Instant measuredAt)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/telemetry/readings")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "externalDeviceId": "%s",
                                  "messageId": "%s",
                                  "readingValue": %s,
                                  "readingUnit": "m3",
                                  "measuredAt": "%s"
                                }
                                """
                                .formatted(externalDeviceId, messageId, value, measuredAt)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void correctMeterReading(UUID tenantId, UUID readingId, double correctedValue) throws Exception {
        mockMvc.perform(post("/api/v1/telemetry/readings/{id}/correct", readingId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "correctedValue": %s,
                                  "correctedUnit": "m3",
                                  "reason": "RLS correction test"
                                }
                                """
                                .formatted(correctedValue)))
                .andExpect(status().isOk());
    }

    private int countMeterReadingCorrectionsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs =
                    connection.createStatement().executeQuery("SELECT count(*) FROM meter_reading_corrections")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countMeterReadingCorrectionsForReadingAsAppUser(UUID tenantId, UUID meterReadingId)
            throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT count(*) FROM meter_reading_corrections WHERE meter_reading_id = ?")) {
                ps.setObject(1, meterReadingId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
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

    private void createChildLevel(UUID tenantId, UUID parentLevelId, String name, String code, int depth)
            throws Exception {
        mockMvc.perform(post("/api/v1/organization-levels")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "code": "%s",
                                  "depth": %d,
                                  "allowedParentLevelIds": ["%s"]
                                }
                                """
                                .formatted(name, code, depth, parentLevelId)))
                .andExpect(status().isCreated());
    }

    private int countTenantSettingsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM tenant_settings")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private void recordWorkOrderEvidenceNotes(UUID tenantId, UUID workOrderId, String inspectionNotes)
            throws Exception {
        mockMvc.perform(post("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"inspectionNotes": "%s"}
                                """
                                .formatted(inspectionNotes)))
                .andExpect(status().isCreated());
    }

    private void recordWorkOrderEvidenceWithPart(UUID tenantId, UUID levelId, String tag, String partNotes)
            throws Exception {
        UUID orgUnitId = createOrganizationUnit(tenantId, levelId, "Parts store " + tag, "PSTORE-" + tag);
        UUID locationId = createStockLocation(tenantId, orgUnitId, "PLOC-" + tag, "Parts loc " + tag);
        UUID itemId = registerInventoryItemReturningId(tenantId, "PITEM-" + tag);
        mockMvc.perform(post("/api/v1/inventory/movements/receipt")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inventoryItemId": "%s",
                                  "stockLocationId": "%s",
                                  "quantity": 10,
                                  "referenceNumber": "REF-PARTS-%s"
                                }
                                """
                                .formatted(itemId, locationId, tag)))
                .andExpect(status().isCreated());

        UUID holderId = userIdentityService
                .findOrCreate("tenant-user", "tenant-user@aquasense.test", "RLS default admin")
                .getId();
        UUID custodyLocationId = InventoryCustodyTestSupport.fundCustodyFromWarehouse(
                mockMvc,
                objectMapper,
                tenantId,
                "tenant-user",
                "rls-approver",
                "tenant-user",
                holderId,
                orgUnitId,
                locationId,
                itemId,
                5,
                "custody-" + tag);
        UUID workOrderId = createWorkOrder(tenantId, levelId, tag);
        mockMvc.perform(patch("/api/v1/maintenance/work-orders/{id}/assignment", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assignedTo":"%s"}
                                """
                                .formatted(holderId)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inspectionNotes": "RLS parts evidence %s",
                                  "partsUsed": [{
                                    "inventoryItemId": "%s",
                                    "stockLocationId": "%s",
                                    "quantity": "1.000",
                                    "notes": "%s"
                                  }]
                                }
                                """
                                .formatted(tag, itemId, custodyLocationId, partNotes)))
                .andExpect(status().isCreated());
    }

    private void recordWorkOrderEvidenceWithPhoto(UUID tenantId, UUID workOrderId, String caption) throws Exception {
        String storageUri = uploadStoredFileReturningUri(tenantId, "wo-photo-" + workOrderId + ".jpg");
        mockMvc.perform(post("/api/v1/maintenance/work-orders/{id}/evidence", workOrderId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "inspectionNotes": "RLS evidence photo",
                                  "photos": [
                                    {
                                      "storageUri": "%s",
                                      "caption": "%s"
                                    }
                                  ]
                                }
                                """
                                .formatted(storageUri, caption)))
                .andExpect(status().isCreated());
    }

    private int countWorkOrderFieldEvidenceAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM work_order_field_evidence")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listWorkOrderFieldEvidenceNotesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> notes = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery(
                            "SELECT inspection_notes FROM work_order_field_evidence ORDER BY inspection_notes")) {
                while (rs.next()) {
                    notes.add(rs.getString(1));
                }
            }
            return notes;
        }
    }

    private int countWorkOrderEvidencePhotosAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM work_order_evidence_photos")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countWorkOrderPartsUsedAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM work_order_parts_used")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listWorkOrderPartsUsedNotesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> notes = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT notes FROM work_order_parts_used ORDER BY notes")) {
                while (rs.next()) {
                    notes.add(rs.getString(1));
                }
            }
            return notes;
        }
    }

    private List<String> listWorkOrderEvidencePhotoCaptionsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> captions = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT caption FROM work_order_evidence_photos ORDER BY caption")) {
                while (rs.next()) {
                    captions.add(rs.getString(1));
                }
            }
            return captions;
        }
    }

    private void createPaymentReconciliation(UUID tenantId, UUID levelId, String tag, String amount) throws Exception {
        CustomerConnectionIds connectionIds = createServiceConnectionReturningIds(tenantId, levelId, "PYREC-" + tag);
        String providerReference = "PRV-" + tag;
        String statementReference = "STMT-" + tag;
        UUID paymentId = recordUnallocatedManualPayment(
                tenantId, connectionIds.customerId(), providerReference, amount, "idem-" + tag.toLowerCase());
        UUID batchId = importPaymentStatementBatchReturningId(tenantId, statementReference, providerReference, amount);
        mockMvc.perform(post("/api/v1/payments/reconciliation/batches/{id}/match", batchId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/payments/{id}/reconcile", paymentId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reconciliationReference": "%s",
                                  "notes": "RLS reconciliation %s"
                                }
                                """
                                .formatted(statementReference, tag)))
                .andExpect(status().isOk());
    }

    private UUID recordUnallocatedManualPayment(
            UUID tenantId, UUID customerId, String providerReference, String amount, String idempotencyKey)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/payments/manual")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "%s",
                                  "amount": %s,
                                  "providerReference": "%s",
                                  "idempotencyKey": "%s",
                                  "receivedAt": "2026-08-15T10:00:00Z",
                                  "allocations": []
                                }
                                """
                                .formatted(customerId, amount, providerReference, idempotencyKey)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID importPaymentStatementBatchReturningId(
            UUID tenantId, String statementReference, String lineProviderReference, String lineAmount)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/payments/reconciliation/statements")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provider": "MANUAL",
                                  "statementReference": "%s",
                                  "periodFrom": "2026-01-01",
                                  "periodTo": "2026-01-31",
                                  "lines": [
                                    {
                                      "providerReference": "%s",
                                      "amount": %s,
                                      "transactionAt": "2026-01-15T10:00:00Z"
                                    }
                                  ]
                                }
                                """
                                .formatted(statementReference, lineProviderReference, lineAmount)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private int countPaymentReconciliationsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM payment_reconciliations")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listPaymentReconciliationReferencesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> refs = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery(
                            "SELECT reconciliation_reference FROM payment_reconciliations ORDER BY reconciliation_reference")) {
                while (rs.next()) {
                    refs.add(rs.getString(1));
                }
            }
            return refs;
        }
    }

    private void importPaymentStatementBatch(UUID tenantId, String statementReference) throws Exception {
        mockMvc.perform(post("/api/v1/payments/reconciliation/statements")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provider": "MANUAL",
                                  "statementReference": "%s",
                                  "periodFrom": "2026-01-01",
                                  "periodTo": "2026-01-31",
                                  "lines": [
                                    {
                                      "providerReference": "LINE-%s",
                                      "amount": 1.00,
                                      "transactionAt": "2026-01-15T10:00:00Z"
                                    }
                                  ]
                                }
                                """
                                .formatted(statementReference, statementReference)))
                .andExpect(status().isCreated());
    }

    private int countPaymentStatementBatchesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM payment_statement_batches")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private int countPaymentStatementLinesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM payment_statement_lines")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<String> listPaymentStatementReferencesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            List<String> refs = new ArrayList<>();
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery(
                            "SELECT statement_reference FROM payment_statement_batches ORDER BY statement_reference")) {
                while (rs.next()) {
                    refs.add(rs.getString(1));
                }
            }
            return refs;
        }
    }

    private int countOrganizationLevelRulesAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection
                    .createStatement()
                    .executeQuery("SELECT count(*) FROM organization_level_rules")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private UUID createTenantRoleReturningId(UUID tenantId, String codePrefix, String name) throws Exception {
        String code = codePrefix + "-" + UUID.randomUUID().toString().substring(0, 8);
        MvcResult result = mockMvc.perform(post("/api/v1/roles")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "code": "%s",
                                  "description": "RLS isolation role"
                                }
                                """
                                .formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID assignUserRoleReturningId(UUID tenantId, UUID userId, UUID roleId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/user-roles")
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"%s\",\"roleId\":\"%s\"}".formatted(userId, roleId)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(
                objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText());
    }

    private void replaceRolePermissions(UUID tenantId, UUID roleId, List<String> permissionCodes) throws Exception {
        String json =
                objectMapper.writeValueAsString(java.util.Map.of("permissionCodes", permissionCodes));
        mockMvc.perform(put("/api/v1/roles/{roleId}/permissions", roleId)
                        .with(TenantTestAuthentication.memberOfTenant(tenantId))
                        .with(TenantTestAuthentication.withTenantHeader(tenantId))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk());
    }

    private int countRoleByIdAsAppUser(UUID tenantId, UUID roleId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps = connection.prepareStatement("SELECT count(*) FROM roles WHERE id = ?")) {
                ps.setObject(1, roleId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countUserRoleByIdAsAppUser(UUID tenantId, UUID userRoleId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM user_roles WHERE id = ?")) {
                ps.setObject(1, userRoleId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countRolePermissionsForRoleAsAppUser(UUID tenantId, UUID roleId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM role_permissions WHERE role_id = ?")) {
                ps.setObject(1, roleId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countSupportTicketSequenceRowAsAppUser(UUID tenantContext, UUID sequenceTenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantContext);
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT count(*) FROM support_ticket_sequences WHERE tenant_id = ?")) {
                ps.setObject(1, sequenceTenantId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }

    private int countPermissionsAsAppUser(UUID tenantId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (ResultSet rs = connection.createStatement().executeQuery("SELECT count(*) FROM permissions")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private boolean permissionCodeExistsAsAppUser(UUID tenantId, String code) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM permissions WHERE code = ?")) {
                ps.setString(1, code);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1) == 1;
                }
            }
        }
    }

    private int countTenantMembershipByIdAsAppUser(UUID tenantId, UUID membershipId) throws Exception {
        try (Connection connection = appConnection()) {
            setTenantOnConnection(connection, tenantId);
            try (PreparedStatement ps =
                    connection.prepareStatement("SELECT count(*) FROM tenant_memberships WHERE id = ?")) {
                ps.setObject(1, membershipId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        }
    }
}
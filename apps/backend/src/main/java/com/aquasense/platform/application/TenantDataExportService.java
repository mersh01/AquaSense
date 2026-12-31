package com.aquasense.platform.application;

import com.aquasense.platform.api.TenantDataExport;
import com.aquasense.platform.infrastructure.TenantEntity;
import com.aquasense.platform.infrastructure.TenantRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class TenantDataExportService {

    static final int MAX_ROWS_PER_COLLECTION = 1_000;

    private static final TypeReference<Map<String, Object>> JSON_MAP = new TypeReference<>() {};

    private final TenantRepository tenantRepository;
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public TenantDataExportService(
            TenantRepository tenantRepository, NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.tenantRepository = tenantRepository;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public TenantDataExport export(UUID tenantId) {
        TenantEntity tenant = tenantRepository.findById(tenantId).orElseThrow(() -> new TenantNotFoundException(tenantId));
        MapSqlParameterSource params = new MapSqlParameterSource("tenantId", tenantId);
        MapSqlParameterSource limited = new MapSqlParameterSource("tenantId", tenantId)
                .addValue("limit", MAX_ROWS_PER_COLLECTION);

        return new TenantDataExport(
                TenantDataExport.CURRENT_FORMAT_VERSION,
                Instant.now(),
                toTenantSection(tenant),
                loadSettings(params),
                loadOrganizationLevels(params),
                loadOrganizationUnits(params),
                loadOrganizationLevelRules(limited),
                loadCustomers(limited),
                loadCustomerAccounts(limited),
                loadCustomerAccountOwnershipHistory(limited),
                loadServiceConnections(limited),
                loadServiceConnectionOrganizationAssignmentHistory(limited),
                loadServiceConnectionServiceAreaAssignmentHistory(limited),
                loadDevices(limited),
                loadSupportTickets(limited),
                loadInvoices(limited),
                loadWorkOrders(limited),
                loadPaymentTransactions(limited),
                loadBillingPeriods(limited),
                loadBillingBulkIssuanceJobs(limited),
                loadBillingBulkIssuanceJobResults(limited),
                loadMaintenanceRequests(limited),
                loadTariffPlans(limited),
                loadAlerts(limited),
                loadInvoiceItems(limited),
                loadMeterReadings(limited),
                loadTariffRules(limited),
                loadDeviceInstallations(limited),
                loadDeviceCredentials(limited),
                loadPaymentAllocations(limited),
                loadFinancialLedgerEntries(limited),
                loadServiceConnectionStatusHistory(limited),
                loadServiceConnectionStatusChangeRequests(limited),
                loadInvoiceAdjustments(limited),
                loadCustomerUserLinks(limited),
                loadPaymentRefunds(limited),
                loadPaymentRefundAllocations(limited),
                loadPaymentStatementBatches(limited),
                loadPaymentStatementLines(limited),
                loadPaymentReconciliations(limited),
                loadSupportTicketLinks(limited),
                loadWorkOrderStatusHistory(limited),
                loadWorkOrderFieldEvidence(limited),
                loadWorkOrderEvidencePhotos(limited),
                loadWorkOrderPartsUsed(limited),
                loadAlertHistory(limited),
                loadPreventiveMaintenanceSchedules(limited),
                loadMeterReadingCorrections(limited),
                loadGeographicAssetLocationHistory(limited),
                loadStockCountSessions(limited),
                loadStockCountLines(limited),
                loadSupportTicketStatusHistory(limited),
                loadGeographicAssets(limited),
                loadStockMovements(limited),
                loadInventoryItems(limited),
                loadStockLocations(limited),
                loadStockBalances(limited),
                loadInventorySerialUnits(limited),
                loadServiceBoundaries(limited),
                loadStoredFiles(limited),
                loadTelemetryIngestionFailures(limited),
                loadManualMeterReadingSubmissions(limited),
                loadPlatformTenantLifecycleRequests(limited),
                loadTenantAuditLogs(limited),
                loadRecordCounts(tenantId));
    }

    private TenantDataExport.TenantExportSection toTenantSection(TenantEntity tenant) {
        return new TenantDataExport.TenantExportSection(
                tenant.getId(),
                tenant.getName(),
                tenant.getCode(),
                tenant.getStatus().name(),
                tenant.getTimezone(),
                tenant.getCurrencyCode(),
                tenant.getContactEmail(),
                tenant.getContactPhone(),
                tenant.isNationalReportingParticipant());
    }

    private List<TenantDataExport.TenantSettingExport> loadSettings(MapSqlParameterSource params) {
        return jdbc.query(
                """
                        SELECT setting_key, setting_value::text AS setting_value
                        FROM tenant_settings
                        WHERE tenant_id = :tenantId
                        ORDER BY setting_key
                        """,
                params,
                (rs, rowNum) -> {
                    try {
                        Map<String, Object> value =
                                objectMapper.readValue(rs.getString("setting_value"), JSON_MAP);
                        return new TenantDataExport.TenantSettingExport(
                                rs.getString("setting_key"), TenantSettingsService.publicValues(value));
                    } catch (Exception ex) {
                        throw new IllegalStateException("Failed to parse tenant setting JSON", ex);
                    }
                });
    }

    private List<TenantDataExport.OrganizationLevelExport> loadOrganizationLevels(MapSqlParameterSource params) {
        return jdbc.query(
                """
                        SELECT id, name, code, depth
                        FROM organization_levels
                        WHERE tenant_id = :tenantId
                        ORDER BY depth, code
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.OrganizationLevelExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("name"),
                                rs.getString("code"),
                                rs.getInt("depth")));
    }

    private List<TenantDataExport.OrganizationUnitExport> loadOrganizationUnits(MapSqlParameterSource params) {
        return jdbc.query(
                """
                        SELECT id, level_id, parent_id, name, code, status
                        FROM organization_units
                        WHERE tenant_id = :tenantId
                        ORDER BY code
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.OrganizationUnitExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("level_id", UUID.class),
                                rs.getObject("parent_id", UUID.class),
                                rs.getString("name"),
                                rs.getString("code"),
                                rs.getString("status")));
    }

    private TenantDataExport.ExportCollection<TenantDataExport.OrganizationLevelRuleExport>
            loadOrganizationLevelRules(MapSqlParameterSource params) {
        long total = countTable("organization_level_rules", params.getValue("tenantId"));
        List<TenantDataExport.OrganizationLevelRuleExport> items = jdbc.query(
                """
                        SELECT id, parent_level_id, child_level_id, created_at
                        FROM organization_level_rules
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.OrganizationLevelRuleExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("parent_level_id", UUID.class),
                                rs.getObject("child_level_id", UUID.class),
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.CustomerExport> loadCustomers(
            MapSqlParameterSource params) {
        long total = countTable("customers", params.getValue("tenantId"));
        List<TenantDataExport.CustomerExport> items = jdbc.query(
                """
                        SELECT id, customer_number, customer_type, full_name, phone, email, status
                        FROM customers
                        WHERE tenant_id = :tenantId
                        ORDER BY customer_number
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.CustomerExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("customer_number"),
                                rs.getString("customer_type"),
                                rs.getString("full_name"),
                                rs.getString("phone"),
                                rs.getString("email"),
                                rs.getString("status")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.CustomerAccountExport> loadCustomerAccounts(
            MapSqlParameterSource params) {
        long total = countTable("customer_accounts", params.getValue("tenantId"));
        List<TenantDataExport.CustomerAccountExport> items = jdbc.query(
                """
                        SELECT id, customer_id, account_number, account_type, status, billing_customer_class
                        FROM customer_accounts
                        WHERE tenant_id = :tenantId
                        ORDER BY account_number
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.CustomerAccountExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("customer_id", UUID.class),
                                rs.getString("account_number"),
                                rs.getString("account_type"),
                                rs.getString("status"),
                                rs.getString("billing_customer_class")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.CustomerAccountOwnershipHistoryExport>
            loadCustomerAccountOwnershipHistory(MapSqlParameterSource params) {
        long total = countTable("customer_account_ownership_history", params.getValue("tenantId"));
        List<TenantDataExport.CustomerAccountOwnershipHistoryExport> items = jdbc.query(
                """
                        SELECT id, account_id, customer_id, effective_from, effective_until, transfer_reason
                        FROM customer_account_ownership_history
                        WHERE tenant_id = :tenantId
                        ORDER BY effective_from DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.CustomerAccountOwnershipHistoryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("account_id", UUID.class),
                                rs.getObject("customer_id", UUID.class),
                                rs.getTimestamp("effective_from").toInstant(),
                                rs.getTimestamp("effective_until") != null
                                        ? rs.getTimestamp("effective_until").toInstant()
                                        : null,
                                rs.getString("transfer_reason")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.ServiceConnectionExport> loadServiceConnections(
            MapSqlParameterSource params) {
        long total = countTable("service_connections", params.getValue("tenantId"));
        List<TenantDataExport.ServiceConnectionExport> items = jdbc.query(
                """
                        SELECT id, customer_id, account_id, organization_unit_id, service_boundary_id,
                               connection_number, service_type, status, service_address,
                               service_latitude, service_longitude, service_location_source,
                               service_location_accuracy_meters
                        FROM service_connections
                        WHERE tenant_id = :tenantId
                        ORDER BY connection_number
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.ServiceConnectionExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("customer_id", UUID.class),
                                rs.getObject("account_id", UUID.class),
                                rs.getObject("organization_unit_id", UUID.class),
                                rs.getObject("service_boundary_id", UUID.class),
                                rs.getString("connection_number"),
                                rs.getString("service_type"),
                                rs.getString("status"),
                                rs.getString("service_address"),
                                rs.getBigDecimal("service_latitude"),
                                rs.getBigDecimal("service_longitude"),
                                rs.getString("service_location_source"),
                                rs.getBigDecimal("service_location_accuracy_meters")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.ServiceConnectionOrganizationAssignmentHistoryExport>
            loadServiceConnectionOrganizationAssignmentHistory(MapSqlParameterSource params) {
        long total = countTable("service_connection_organization_assignment_history", params.getValue("tenantId"));
        List<TenantDataExport.ServiceConnectionOrganizationAssignmentHistoryExport> items = jdbc.query(
                """
                        SELECT id, connection_id, organization_unit_id, effective_from, effective_until,
                               assignment_reason
                        FROM service_connection_organization_assignment_history
                        WHERE tenant_id = :tenantId
                        ORDER BY connection_id, effective_from
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.ServiceConnectionOrganizationAssignmentHistoryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("connection_id", UUID.class),
                                rs.getObject("organization_unit_id", UUID.class),
                                rs.getTimestamp("effective_from").toInstant(),
                                rs.getTimestamp("effective_until") != null
                                        ? rs.getTimestamp("effective_until").toInstant()
                                        : null,
                                rs.getString("assignment_reason")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.ServiceConnectionServiceAreaAssignmentHistoryExport>
            loadServiceConnectionServiceAreaAssignmentHistory(MapSqlParameterSource params) {
        long total = countTable("service_connection_service_area_assignment_history", params.getValue("tenantId"));
        List<TenantDataExport.ServiceConnectionServiceAreaAssignmentHistoryExport> items = jdbc.query(
                """
                        SELECT id, connection_id, service_boundary_id, effective_from, effective_until,
                               assignment_reason
                        FROM service_connection_service_area_assignment_history
                        WHERE tenant_id = :tenantId
                        ORDER BY connection_id, effective_from
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.ServiceConnectionServiceAreaAssignmentHistoryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("connection_id", UUID.class),
                                rs.getObject("service_boundary_id", UUID.class),
                                rs.getTimestamp("effective_from").toInstant(),
                                rs.getTimestamp("effective_until") != null
                                        ? rs.getTimestamp("effective_until").toInstant()
                                        : null,
                                rs.getString("assignment_reason")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.DeviceExport> loadDevices(MapSqlParameterSource params) {
        long total = countTable("devices", params.getValue("tenantId"));
        List<TenantDataExport.DeviceExport> items = jdbc.query(
                """
                        SELECT id, device_model_id, serial_number, external_device_id, status,
                               firmware_version, last_seen_at, install_latitude, install_longitude,
                               install_location_source, install_location_accuracy_meters
                        FROM devices
                        WHERE tenant_id = :tenantId
                        ORDER BY serial_number
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.DeviceExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("device_model_id", UUID.class),
                                rs.getString("serial_number"),
                                rs.getString("external_device_id"),
                                rs.getString("status"),
                                rs.getString("firmware_version"),
                                rs.getTimestamp("last_seen_at") != null
                                        ? rs.getTimestamp("last_seen_at").toInstant()
                                        : null,
                                rs.getBigDecimal("install_latitude"),
                                rs.getBigDecimal("install_longitude"),
                                rs.getString("install_location_source"),
                                rs.getBigDecimal("install_location_accuracy_meters")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.SupportTicketExport> loadSupportTickets(
            MapSqlParameterSource params) {
        long total = countTable("support_tickets", params.getValue("tenantId"));
        List<TenantDataExport.SupportTicketExport> items = jdbc.query(
                """
                        SELECT id, ticket_number, customer_id, service_connection_id,
                               category, subject, priority, status, assigned_to,
                               created_at, resolved_at, closed_at, first_responded_at,
                               sla_response_due_at, sla_resolution_due_at
                        FROM support_tickets
                        WHERE tenant_id = :tenantId
                        ORDER BY ticket_number
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.SupportTicketExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("ticket_number"),
                                rs.getObject("customer_id", UUID.class),
                                rs.getObject("service_connection_id", UUID.class),
                                rs.getString("category"),
                                rs.getString("subject"),
                                rs.getString("priority"),
                                rs.getString("status"),
                                rs.getObject("assigned_to", UUID.class),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("resolved_at") != null
                                        ? rs.getTimestamp("resolved_at").toInstant()
                                        : null,
                                rs.getTimestamp("closed_at") != null
                                        ? rs.getTimestamp("closed_at").toInstant()
                                        : null,
                                rs.getTimestamp("first_responded_at") != null
                                        ? rs.getTimestamp("first_responded_at").toInstant()
                                        : null,
                                rs.getTimestamp("sla_response_due_at") != null
                                        ? rs.getTimestamp("sla_response_due_at").toInstant()
                                        : null,
                                rs.getTimestamp("sla_resolution_due_at") != null
                                        ? rs.getTimestamp("sla_resolution_due_at").toInstant()
                                        : null));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.InvoiceExport> loadInvoices(MapSqlParameterSource params) {
        long total = countTable("invoices", params.getValue("tenantId"));
        List<TenantDataExport.InvoiceExport> items = jdbc.query(
                """
                        SELECT id, invoice_number, customer_id, service_connection_id, billing_period_id,
                               status, issue_date, due_date, subtotal, total_amount, paid_amount, currency_code
                        FROM invoices
                        WHERE tenant_id = :tenantId
                        ORDER BY invoice_number
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.InvoiceExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("invoice_number"),
                                rs.getObject("customer_id", UUID.class),
                                rs.getObject("service_connection_id", UUID.class),
                                rs.getObject("billing_period_id", UUID.class),
                                rs.getString("status"),
                                rs.getObject("issue_date", LocalDate.class),
                                rs.getObject("due_date", LocalDate.class),
                                rs.getBigDecimal("subtotal"),
                                rs.getBigDecimal("total_amount"),
                                rs.getBigDecimal("paid_amount"),
                                rs.getString("currency_code")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.WorkOrderExport> loadWorkOrders(
            MapSqlParameterSource params) {
        long total = countTable("work_orders", params.getValue("tenantId"));
        List<TenantDataExport.WorkOrderExport> items = jdbc.query(
                """
                        SELECT id, work_order_number, maintenance_request_id, organization_unit_id, status, scheduled_at,
                               site_latitude, site_longitude, site_location_source,
                               site_location_accuracy_meters
                        FROM work_orders
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at NULLS LAST, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.WorkOrderExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("work_order_number"),
                                rs.getObject("maintenance_request_id", UUID.class),
                                rs.getObject("organization_unit_id", UUID.class),
                                rs.getString("status"),
                                rs.getTimestamp("scheduled_at") != null
                                        ? rs.getTimestamp("scheduled_at").toInstant()
                                        : null,
                                rs.getBigDecimal("site_latitude"),
                                rs.getBigDecimal("site_longitude"),
                                rs.getString("site_location_source"),
                                rs.getBigDecimal("site_location_accuracy_meters")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.PaymentTransactionExport> loadPaymentTransactions(
            MapSqlParameterSource params) {
        long total = countTable("payment_transactions", params.getValue("tenantId"));
        List<TenantDataExport.PaymentTransactionExport> items = jdbc.query(
                """
                        SELECT id, customer_id, provider, provider_reference, amount,
                               currency_code, status, received_at
                        FROM payment_transactions
                        WHERE tenant_id = :tenantId
                        ORDER BY provider_reference
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.PaymentTransactionExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("customer_id", UUID.class),
                                rs.getString("provider"),
                                rs.getString("provider_reference"),
                                rs.getBigDecimal("amount"),
                                rs.getString("currency_code"),
                                rs.getString("status"),
                                rs.getTimestamp("received_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.BillingPeriodExport> loadBillingPeriods(
            MapSqlParameterSource params) {
        long total = countTable("billing_periods", params.getValue("tenantId"));
        List<TenantDataExport.BillingPeriodExport> items = jdbc.query(
                """
                        SELECT id, name, start_date, end_date, status
                        FROM billing_periods
                        WHERE tenant_id = :tenantId
                        ORDER BY start_date DESC, name
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.BillingPeriodExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("name"),
                                rs.getObject("start_date", LocalDate.class),
                                rs.getObject("end_date", LocalDate.class),
                                rs.getString("status")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.BillingBulkIssuanceJobExport>
            loadBillingBulkIssuanceJobs(MapSqlParameterSource params) {
        long total = countTable("billing_bulk_issuance_jobs", params.getValue("tenantId"));
        List<TenantDataExport.BillingBulkIssuanceJobExport> items = jdbc.query(
                """
                        SELECT id, billing_period_id, tariff_plan_id, status, page_size, max_connections,
                               connections_processed, issued_count, skipped_count, failed_count,
                               total_connection_pages, last_error, created_at, started_at, completed_at
                        FROM billing_bulk_issuance_jobs
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.BillingBulkIssuanceJobExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("billing_period_id", UUID.class),
                                rs.getObject("tariff_plan_id", UUID.class),
                                rs.getString("status"),
                                rs.getInt("page_size"),
                                rs.getInt("max_connections"),
                                rs.getInt("connections_processed"),
                                rs.getInt("issued_count"),
                                rs.getInt("skipped_count"),
                                rs.getInt("failed_count"),
                                rs.getObject("total_connection_pages", Integer.class),
                                rs.getString("last_error"),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("started_at") != null
                                        ? rs.getTimestamp("started_at").toInstant()
                                        : null,
                                rs.getTimestamp("completed_at") != null
                                        ? rs.getTimestamp("completed_at").toInstant()
                                        : null));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.BillingBulkIssuanceJobResultExport>
            loadBillingBulkIssuanceJobResults(MapSqlParameterSource params) {
        long total = countTable("billing_bulk_issuance_job_results", params.getValue("tenantId"));
        List<TenantDataExport.BillingBulkIssuanceJobResultExport> items = jdbc.query(
                """
                        SELECT id, job_id, service_connection_id, result_status, result_reason,
                               invoice_id, invoice_number
                        FROM billing_bulk_issuance_job_results
                        WHERE tenant_id = :tenantId
                        ORDER BY job_id, service_connection_id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.BillingBulkIssuanceJobResultExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("job_id", UUID.class),
                                rs.getObject("service_connection_id", UUID.class),
                                rs.getString("result_status"),
                                rs.getString("result_reason"),
                                rs.getObject("invoice_id", UUID.class),
                                rs.getString("invoice_number")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.MaintenanceRequestExport> loadMaintenanceRequests(
            MapSqlParameterSource params) {
        long total = countTable("maintenance_requests", params.getValue("tenantId"));
        List<TenantDataExport.MaintenanceRequestExport> items = jdbc.query(
                """
                        SELECT id, service_connection_id, issue_type, priority, status
                        FROM maintenance_requests
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC NULLS LAST, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.MaintenanceRequestExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("service_connection_id", UUID.class),
                                rs.getString("issue_type"),
                                rs.getString("priority"),
                                rs.getString("status")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.TariffPlanExport> loadTariffPlans(
            MapSqlParameterSource params) {
        long total = countTable("tariff_plans", params.getValue("tenantId"));
        List<TenantDataExport.TariffPlanExport> items = jdbc.query(
                """
                        SELECT id, code, name, status, effective_from, customer_class
                        FROM tariff_plans
                        WHERE tenant_id = :tenantId
                        ORDER BY code
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.TariffPlanExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("code"),
                                rs.getString("name"),
                                rs.getString("status"),
                                rs.getTimestamp("effective_from").toInstant(),
                                rs.getString("customer_class")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.AlertExport> loadAlerts(
            MapSqlParameterSource params) {
        long total = countTable("alerts", params.getValue("tenantId"));
        List<TenantDataExport.AlertExport> items = jdbc.query(
                """
                        SELECT id, alert_type, severity, status, title, dedupe_key
                        FROM alerts
                        WHERE tenant_id = :tenantId
                        ORDER BY last_occurred_at DESC NULLS LAST, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.AlertExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("alert_type"),
                                rs.getString("severity"),
                                rs.getString("status"),
                                rs.getString("title"),
                                rs.getString("dedupe_key")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.InvoiceItemExport> loadInvoiceItems(
            MapSqlParameterSource params) {
        long total = countTable("invoice_items", params.getValue("tenantId"));
        List<TenantDataExport.InvoiceItemExport> items = jdbc.query(
                """
                        SELECT id, invoice_id, line_number, description, quantity,
                               unit_price, amount, item_type
                        FROM invoice_items
                        WHERE tenant_id = :tenantId
                        ORDER BY invoice_id, line_number
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.InvoiceItemExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("invoice_id", UUID.class),
                                rs.getInt("line_number"),
                                rs.getString("description"),
                                rs.getBigDecimal("quantity"),
                                rs.getBigDecimal("unit_price"),
                                rs.getBigDecimal("amount"),
                                rs.getString("item_type")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.MeterReadingExport> loadMeterReadings(
            MapSqlParameterSource params) {
        long total = countTable("meter_readings", params.getValue("tenantId"));
        List<TenantDataExport.MeterReadingExport> items = jdbc.query(
                """
                        SELECT id, device_id, message_id, reading_value, reading_unit,
                               measured_at, validation_status
                        FROM meter_readings
                        WHERE tenant_id = :tenantId
                        ORDER BY measured_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.MeterReadingExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("device_id", UUID.class),
                                rs.getString("message_id"),
                                rs.getBigDecimal("reading_value"),
                                rs.getString("reading_unit"),
                                rs.getTimestamp("measured_at").toInstant(),
                                rs.getString("validation_status")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.TariffRuleExport> loadTariffRules(
            MapSqlParameterSource params) {
        long total = countTable("tariff_rules", params.getValue("tenantId"));
        List<TenantDataExport.TariffRuleExport> items = jdbc.query(
                """
                        SELECT id, tariff_plan_id, minimum_usage, maximum_usage,
                               unit_price, fixed_charge, calculation_type
                        FROM tariff_rules
                        WHERE tenant_id = :tenantId
                        ORDER BY tariff_plan_id, minimum_usage NULLS FIRST, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.TariffRuleExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("tariff_plan_id", UUID.class),
                                rs.getBigDecimal("minimum_usage"),
                                rs.getBigDecimal("maximum_usage"),
                                rs.getBigDecimal("unit_price"),
                                rs.getBigDecimal("fixed_charge"),
                                rs.getString("calculation_type")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.DeviceInstallationExport> loadDeviceInstallations(
            MapSqlParameterSource params) {
        long total = countTable("device_installations", params.getValue("tenantId"));
        List<TenantDataExport.DeviceInstallationExport> items = jdbc.query(
                """
                        SELECT id, device_id, service_connection_id, installed_at,
                               removed_at, installation_status
                        FROM device_installations
                        WHERE tenant_id = :tenantId
                        ORDER BY installed_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.DeviceInstallationExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("device_id", UUID.class),
                                rs.getObject("service_connection_id", UUID.class),
                                rs.getTimestamp("installed_at").toInstant(),
                                rs.getTimestamp("removed_at") != null
                                        ? rs.getTimestamp("removed_at").toInstant()
                                        : null,
                                rs.getString("installation_status")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.DeviceCredentialExport> loadDeviceCredentials(
            MapSqlParameterSource params) {
        long total = countTable("device_credentials", params.getValue("tenantId"));
        List<TenantDataExport.DeviceCredentialExport> items = jdbc.query(
                """
                        SELECT id, device_id, credential_type, created_at, revoked_at
                        FROM device_credentials
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.DeviceCredentialExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("device_id", UUID.class),
                                rs.getString("credential_type"),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("revoked_at") != null
                                        ? rs.getTimestamp("revoked_at").toInstant()
                                        : null));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.PaymentAllocationExport> loadPaymentAllocations(
            MapSqlParameterSource params) {
        long total = countTable("payment_allocations", params.getValue("tenantId"));
        List<TenantDataExport.PaymentAllocationExport> items = jdbc.query(
                """
                        SELECT id, payment_transaction_id, invoice_id, allocated_amount
                        FROM payment_allocations
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.PaymentAllocationExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("payment_transaction_id", UUID.class),
                                rs.getObject("invoice_id", UUID.class),
                                rs.getBigDecimal("allocated_amount")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.FinancialLedgerEntryExport> loadFinancialLedgerEntries(
            MapSqlParameterSource params) {
        long total = countTable("financial_ledger_entries", params.getValue("tenantId"));
        List<TenantDataExport.FinancialLedgerEntryExport> items = jdbc.query(
                """
                        SELECT id, customer_id, entry_type, signed_amount, currency_code,
                               source_module, source_entity_id, reference_code, effective_at
                        FROM financial_ledger_entries
                        WHERE tenant_id = :tenantId
                        ORDER BY effective_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.FinancialLedgerEntryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("customer_id", UUID.class),
                                rs.getString("entry_type"),
                                rs.getBigDecimal("signed_amount"),
                                rs.getString("currency_code"),
                                rs.getString("source_module"),
                                rs.getObject("source_entity_id", UUID.class),
                                rs.getString("reference_code"),
                                rs.getTimestamp("effective_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.ServiceConnectionStatusHistoryExport>
            loadServiceConnectionStatusHistory(MapSqlParameterSource params) {
        long total = countTable("service_connection_status_history", params.getValue("tenantId"));
        List<TenantDataExport.ServiceConnectionStatusHistoryExport> items = jdbc.query(
                """
                        SELECT id, connection_id, from_status, to_status, changed_at, notes
                        FROM service_connection_status_history
                        WHERE tenant_id = :tenantId
                        ORDER BY changed_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.ServiceConnectionStatusHistoryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("connection_id", UUID.class),
                                rs.getString("from_status"),
                                rs.getString("to_status"),
                                rs.getTimestamp("changed_at").toInstant(),
                                rs.getString("notes")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.ServiceConnectionStatusChangeRequestExport>
            loadServiceConnectionStatusChangeRequests(MapSqlParameterSource params) {
        long total = countTable("service_connection_status_change_requests", params.getValue("tenantId"));
        List<TenantDataExport.ServiceConnectionStatusChangeRequestExport> items = jdbc.query(
                """
                        SELECT id, connection_id, from_status, to_status, status, notes,
                               requested_at, decided_at, decision_reason
                        FROM service_connection_status_change_requests
                        WHERE tenant_id = :tenantId
                        ORDER BY requested_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.ServiceConnectionStatusChangeRequestExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("connection_id", UUID.class),
                                rs.getString("from_status"),
                                rs.getString("to_status"),
                                rs.getString("status"),
                                rs.getString("notes"),
                                rs.getTimestamp("requested_at").toInstant(),
                                rs.getTimestamp("decided_at") != null
                                        ? rs.getTimestamp("decided_at").toInstant()
                                        : null,
                                rs.getString("decision_reason")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.InvoiceAdjustmentExport> loadInvoiceAdjustments(
            MapSqlParameterSource params) {
        long total = countTable("invoice_adjustments", params.getValue("tenantId"));
        List<TenantDataExport.InvoiceAdjustmentExport> items = jdbc.query(
                """
                        SELECT id, invoice_id, adjustment_type, amount, reason, status, created_at
                        FROM invoice_adjustments
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.InvoiceAdjustmentExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("invoice_id", UUID.class),
                                rs.getString("adjustment_type"),
                                rs.getBigDecimal("amount"),
                                rs.getString("reason"),
                                rs.getString("status"),
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.CustomerUserLinkExport> loadCustomerUserLinks(
            MapSqlParameterSource params) {
        long total = countTable("customer_user_links", params.getValue("tenantId"));
        List<TenantDataExport.CustomerUserLinkExport> items = jdbc.query(
                """
                        SELECT id, customer_id, user_id, status, created_at
                        FROM customer_user_links
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.CustomerUserLinkExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("customer_id", UUID.class),
                                rs.getObject("user_id", UUID.class),
                                rs.getString("status"),
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.PaymentRefundExport> loadPaymentRefunds(
            MapSqlParameterSource params) {
        long total = countTable("payment_refunds", params.getValue("tenantId"));
        List<TenantDataExport.PaymentRefundExport> items = jdbc.query(
                """
                        SELECT id, payment_transaction_id, amount, reason, status, refunded_at
                        FROM payment_refunds
                        WHERE tenant_id = :tenantId
                        ORDER BY refunded_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.PaymentRefundExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("payment_transaction_id", UUID.class),
                                rs.getBigDecimal("amount"),
                                rs.getString("reason"),
                                rs.getString("status"),
                                rs.getTimestamp("refunded_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.PaymentRefundAllocationExport>
            loadPaymentRefundAllocations(MapSqlParameterSource params) {
        long total = countTable("payment_refund_allocations", params.getValue("tenantId"));
        List<TenantDataExport.PaymentRefundAllocationExport> items = jdbc.query(
                """
                        SELECT id, payment_refund_id, invoice_id, reversed_amount
                        FROM payment_refund_allocations
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.PaymentRefundAllocationExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("payment_refund_id", UUID.class),
                                rs.getObject("invoice_id", UUID.class),
                                rs.getBigDecimal("reversed_amount")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.PaymentStatementBatchExport>
            loadPaymentStatementBatches(MapSqlParameterSource params) {
        long total = countTable("payment_statement_batches", params.getValue("tenantId"));
        List<TenantDataExport.PaymentStatementBatchExport> items = jdbc.query(
                """
                        SELECT id, provider, statement_reference, period_from, period_to, status,
                               imported_at, matched_at, created_at
                        FROM payment_statement_batches
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.PaymentStatementBatchExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("provider"),
                                rs.getString("statement_reference"),
                                rs.getObject("period_from", LocalDate.class),
                                rs.getObject("period_to", LocalDate.class),
                                rs.getString("status"),
                                rs.getTimestamp("imported_at").toInstant(),
                                rs.getObject("matched_at") != null
                                        ? rs.getTimestamp("matched_at").toInstant()
                                        : null,
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.PaymentStatementLineExport>
            loadPaymentStatementLines(MapSqlParameterSource params) {
        long total = countTable("payment_statement_lines", params.getValue("tenantId"));
        List<TenantDataExport.PaymentStatementLineExport> items = jdbc.query(
                """
                        SELECT id, batch_id, line_number, provider_reference, amount, currency_code,
                               transaction_at, match_status, discrepancy_type, matched_payment_id, created_at
                        FROM payment_statement_lines
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.PaymentStatementLineExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("batch_id", UUID.class),
                                rs.getInt("line_number"),
                                rs.getString("provider_reference"),
                                rs.getBigDecimal("amount"),
                                rs.getString("currency_code"),
                                rs.getTimestamp("transaction_at").toInstant(),
                                rs.getString("match_status"),
                                rs.getString("discrepancy_type"),
                                rs.getObject("matched_payment_id", UUID.class),
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.PaymentReconciliationExport>
            loadPaymentReconciliations(MapSqlParameterSource params) {
        long total = countTable("payment_reconciliations", params.getValue("tenantId"));
        List<TenantDataExport.PaymentReconciliationExport> items = jdbc.query(
                """
                        SELECT id, payment_transaction_id, reconciliation_reference, status, notes,
                               reconciled_at, created_at
                        FROM payment_reconciliations
                        WHERE tenant_id = :tenantId
                        ORDER BY reconciled_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.PaymentReconciliationExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("payment_transaction_id", UUID.class),
                                rs.getString("reconciliation_reference"),
                                rs.getString("status"),
                                rs.getString("notes"),
                                rs.getTimestamp("reconciled_at").toInstant(),
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.SupportTicketLinkExport> loadSupportTicketLinks(
            MapSqlParameterSource params) {
        long total = countTable("support_ticket_links", params.getValue("tenantId"));
        List<TenantDataExport.SupportTicketLinkExport> items = jdbc.query(
                """
                        SELECT id, ticket_id, link_type, linked_entity_id
                        FROM support_ticket_links
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.SupportTicketLinkExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("ticket_id", UUID.class),
                                rs.getString("link_type"),
                                rs.getObject("linked_entity_id", UUID.class)));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.WorkOrderStatusHistoryExport>
            loadWorkOrderStatusHistory(MapSqlParameterSource params) {
        long total = countTable("work_order_status_history", params.getValue("tenantId"));
        List<TenantDataExport.WorkOrderStatusHistoryExport> items = jdbc.query(
                """
                        SELECT id, work_order_id, from_status, to_status, changed_at, notes
                        FROM work_order_status_history
                        WHERE tenant_id = :tenantId
                        ORDER BY changed_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.WorkOrderStatusHistoryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("work_order_id", UUID.class),
                                rs.getString("from_status"),
                                rs.getString("to_status"),
                                rs.getTimestamp("changed_at").toInstant(),
                                rs.getString("notes")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.WorkOrderFieldEvidenceExport>
            loadWorkOrderFieldEvidence(MapSqlParameterSource params) {
        long total = countTable("work_order_field_evidence", params.getValue("tenantId"));
        List<TenantDataExport.WorkOrderFieldEvidenceExport> items = jdbc.query(
                """
                        SELECT id, work_order_id, inspection_notes, installation_details, recorded_at
                        FROM work_order_field_evidence
                        WHERE tenant_id = :tenantId
                        ORDER BY recorded_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.WorkOrderFieldEvidenceExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("work_order_id", UUID.class),
                                rs.getString("inspection_notes"),
                                rs.getString("installation_details"),
                                rs.getTimestamp("recorded_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.WorkOrderEvidencePhotoExport>
            loadWorkOrderEvidencePhotos(MapSqlParameterSource params) {
        long total = countTable("work_order_evidence_photos", params.getValue("tenantId"));
        List<TenantDataExport.WorkOrderEvidencePhotoExport> items = jdbc.query(
                """
                        SELECT id, evidence_id, storage_uri, caption
                        FROM work_order_evidence_photos
                        WHERE tenant_id = :tenantId
                        ORDER BY id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.WorkOrderEvidencePhotoExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("evidence_id", UUID.class),
                                rs.getString("storage_uri"),
                                rs.getString("caption")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.WorkOrderPartUsedExport> loadWorkOrderPartsUsed(
            MapSqlParameterSource params) {
        long total = countTable("work_order_parts_used", params.getValue("tenantId"));
        List<TenantDataExport.WorkOrderPartUsedExport> items = jdbc.query(
                """
                        SELECT id, work_order_id, evidence_id, inventory_item_id, stock_location_id,
                               quantity, stock_movement_id, notes
                        FROM work_order_parts_used
                        WHERE tenant_id = :tenantId
                        ORDER BY id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.WorkOrderPartUsedExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("work_order_id", UUID.class),
                                rs.getObject("evidence_id", UUID.class),
                                rs.getObject("inventory_item_id", UUID.class),
                                rs.getObject("stock_location_id", UUID.class),
                                rs.getBigDecimal("quantity"),
                                rs.getObject("stock_movement_id", UUID.class),
                                rs.getString("notes")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.AlertHistoryExport> loadAlertHistory(
            MapSqlParameterSource params) {
        long total = countTable("alert_history", params.getValue("tenantId"));
        List<TenantDataExport.AlertHistoryExport> items = jdbc.query(
                """
                        SELECT id, alert_id, action, from_status, to_status, created_at, notes
                        FROM alert_history
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.AlertHistoryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("alert_id", UUID.class),
                                rs.getString("action"),
                                rs.getString("from_status"),
                                rs.getString("to_status"),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getString("notes")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.PreventiveMaintenanceScheduleExport>
            loadPreventiveMaintenanceSchedules(MapSqlParameterSource params) {
        long total = countTable("preventive_maintenance_schedules", params.getValue("tenantId"));
        List<TenantDataExport.PreventiveMaintenanceScheduleExport> items = jdbc.query(
                """
                        SELECT id, organization_unit_id, device_id, service_connection_id, title, description,
                               interval_days, next_due_at, last_completed_at, open_work_order_id, status
                        FROM preventive_maintenance_schedules
                        WHERE tenant_id = :tenantId
                        ORDER BY next_due_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.PreventiveMaintenanceScheduleExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("organization_unit_id", UUID.class),
                                rs.getObject("device_id", UUID.class),
                                rs.getObject("service_connection_id", UUID.class),
                                rs.getString("title"),
                                rs.getString("description"),
                                rs.getInt("interval_days"),
                                rs.getTimestamp("next_due_at").toInstant(),
                                rs.getTimestamp("last_completed_at") != null
                                        ? rs.getTimestamp("last_completed_at").toInstant()
                                        : null,
                                rs.getObject("open_work_order_id", UUID.class),
                                rs.getString("status")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.MeterReadingCorrectionExport>
            loadMeterReadingCorrections(MapSqlParameterSource params) {
        long total = countTable("meter_reading_corrections", params.getValue("tenantId"));
        List<TenantDataExport.MeterReadingCorrectionExport> items = jdbc.query(
                """
                        SELECT id, meter_reading_id, original_value, corrected_value, original_unit,
                               corrected_unit, reason, calculation_version, created_at
                        FROM meter_reading_corrections
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.MeterReadingCorrectionExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("meter_reading_id", UUID.class),
                                rs.getBigDecimal("original_value"),
                                rs.getBigDecimal("corrected_value"),
                                rs.getString("original_unit"),
                                rs.getString("corrected_unit"),
                                rs.getString("reason"),
                                rs.getString("calculation_version"),
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.GeographicAssetLocationHistoryExport>
            loadGeographicAssetLocationHistory(MapSqlParameterSource params) {
        long total = countTable("geographic_asset_location_history", params.getValue("tenantId"));
        List<TenantDataExport.GeographicAssetLocationHistoryExport> items = jdbc.query(
                """
                        SELECT id, geographic_asset_id, changed_at, change_kind, latitude, longitude,
                               location_source, accuracy_meters, notes
                        FROM geographic_asset_location_history
                        WHERE tenant_id = :tenantId
                        ORDER BY changed_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.GeographicAssetLocationHistoryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("geographic_asset_id", UUID.class),
                                rs.getTimestamp("changed_at").toInstant(),
                                rs.getString("change_kind"),
                                rs.getBigDecimal("latitude"),
                                rs.getBigDecimal("longitude"),
                                rs.getString("location_source"),
                                rs.getBigDecimal("accuracy_meters"),
                                rs.getString("notes")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.StockCountSessionExport> loadStockCountSessions(
            MapSqlParameterSource params) {
        long total = countTable("stock_count_sessions", params.getValue("tenantId"));
        List<TenantDataExport.StockCountSessionExport> items = jdbc.query(
                """
                        SELECT id, stock_location_id, status, submitted_at, created_at
                        FROM stock_count_sessions
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.StockCountSessionExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("stock_location_id", UUID.class),
                                rs.getString("status"),
                                rs.getTimestamp("submitted_at") != null
                                        ? rs.getTimestamp("submitted_at").toInstant()
                                        : null,
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.StockCountLineExport> loadStockCountLines(
            MapSqlParameterSource params) {
        long total = countTable("stock_count_lines", params.getValue("tenantId"));
        List<TenantDataExport.StockCountLineExport> items = jdbc.query(
                """
                        SELECT id, session_id, inventory_item_id, system_quantity_on_hand, counted_quantity,
                               variance_quantity, line_status, adjustment_movement_id, approved_at, rejection_reason
                        FROM stock_count_lines
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.StockCountLineExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("session_id", UUID.class),
                                rs.getObject("inventory_item_id", UUID.class),
                                rs.getBigDecimal("system_quantity_on_hand"),
                                rs.getBigDecimal("counted_quantity"),
                                rs.getBigDecimal("variance_quantity"),
                                rs.getString("line_status"),
                                rs.getObject("adjustment_movement_id", UUID.class),
                                rs.getTimestamp("approved_at") != null
                                        ? rs.getTimestamp("approved_at").toInstant()
                                        : null,
                                rs.getString("rejection_reason")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.SupportTicketStatusHistoryExport>
            loadSupportTicketStatusHistory(MapSqlParameterSource params) {
        long total = countTable("support_ticket_status_history", params.getValue("tenantId"));
        List<TenantDataExport.SupportTicketStatusHistoryExport> items = jdbc.query(
                """
                        SELECT id, ticket_id, from_status, to_status, changed_at, notes
                        FROM support_ticket_status_history
                        WHERE tenant_id = :tenantId
                        ORDER BY changed_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.SupportTicketStatusHistoryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("ticket_id", UUID.class),
                                rs.getString("from_status"),
                                rs.getString("to_status"),
                                rs.getTimestamp("changed_at").toInstant(),
                                rs.getString("notes")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.GeographicAssetExport> loadGeographicAssets(
            MapSqlParameterSource params) {
        long total = countTable("geographic_assets", params.getValue("tenantId"));
        List<TenantDataExport.GeographicAssetExport> items = jdbc.query(
                """
                        SELECT id, organization_unit_id, asset_type, name, geometry_type, latitude, longitude,
                               location_source, accuracy_meters, linked_device_id, linked_work_order_id,
                               linked_service_connection_id, created_at, updated_at
                        FROM geographic_assets
                        WHERE tenant_id = :tenantId
                        ORDER BY updated_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.GeographicAssetExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("organization_unit_id", UUID.class),
                                rs.getString("asset_type"),
                                rs.getString("name"),
                                rs.getString("geometry_type"),
                                rs.getBigDecimal("latitude"),
                                rs.getBigDecimal("longitude"),
                                rs.getString("location_source"),
                                rs.getBigDecimal("accuracy_meters"),
                                rs.getObject("linked_device_id", UUID.class),
                                rs.getObject("linked_work_order_id", UUID.class),
                                rs.getObject("linked_service_connection_id", UUID.class),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("updated_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.StockMovementExport> loadStockMovements(
            MapSqlParameterSource params) {
        long total = countTable("stock_movements", params.getValue("tenantId"));
        List<TenantDataExport.StockMovementExport> items = jdbc.query(
                """
                        SELECT id, inventory_item_id, stock_location_id, movement_type, quantity,
                               reference_number, related_movement_id, notes, created_at
                        FROM stock_movements
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.StockMovementExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("inventory_item_id", UUID.class),
                                rs.getObject("stock_location_id", UUID.class),
                                rs.getString("movement_type"),
                                rs.getBigDecimal("quantity"),
                                rs.getString("reference_number"),
                                rs.getObject("related_movement_id", UUID.class),
                                rs.getString("notes"),
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.InventoryItemExport> loadInventoryItems(
            MapSqlParameterSource params) {
        long total = countTable("inventory_items", params.getValue("tenantId"));
        List<TenantDataExport.InventoryItemExport> items = jdbc.query(
                """
                        SELECT id, item_code, name, category, unit_of_measure, tracks_serial, minimum_stock,
                               status, created_at, updated_at
                        FROM inventory_items
                        WHERE tenant_id = :tenantId
                        ORDER BY item_code, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.InventoryItemExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("item_code"),
                                rs.getString("name"),
                                rs.getString("category"),
                                rs.getString("unit_of_measure"),
                                rs.getBoolean("tracks_serial"),
                                rs.getBigDecimal("minimum_stock"),
                                rs.getString("status"),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("updated_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.StockLocationExport> loadStockLocations(
            MapSqlParameterSource params) {
        long total = countTable("stock_locations", params.getValue("tenantId"));
        List<TenantDataExport.StockLocationExport> items = jdbc.query(
                """
                        SELECT id, organization_unit_id, name, code, status, created_at, updated_at
                        FROM stock_locations
                        WHERE tenant_id = :tenantId
                        ORDER BY code, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.StockLocationExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("organization_unit_id", UUID.class),
                                rs.getString("name"),
                                rs.getString("code"),
                                rs.getString("status"),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("updated_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.StockBalanceExport> loadStockBalances(
            MapSqlParameterSource params) {
        long total = countTable("stock_balances", params.getValue("tenantId"));
        List<TenantDataExport.StockBalanceExport> items = jdbc.query(
                """
                        SELECT inventory_item_id, stock_location_id, quantity_on_hand, updated_at
                        FROM stock_balances
                        WHERE tenant_id = :tenantId
                        ORDER BY updated_at DESC, inventory_item_id, stock_location_id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.StockBalanceExport(
                                rs.getObject("inventory_item_id", UUID.class),
                                rs.getObject("stock_location_id", UUID.class),
                                rs.getBigDecimal("quantity_on_hand"),
                                rs.getTimestamp("updated_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.InventorySerialUnitExport> loadInventorySerialUnits(
            MapSqlParameterSource params) {
        long total = countTable("inventory_serial_units", params.getValue("tenantId"));
        List<TenantDataExport.InventorySerialUnitExport> items = jdbc.query(
                """
                        SELECT id, inventory_item_id, serial_number, stock_location_id, status, device_id,
                               linked_at, created_at, updated_at
                        FROM inventory_serial_units
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.InventorySerialUnitExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("inventory_item_id", UUID.class),
                                rs.getString("serial_number"),
                                rs.getObject("stock_location_id", UUID.class),
                                rs.getString("status"),
                                rs.getObject("device_id", UUID.class),
                                rs.getObject("linked_at") != null
                                        ? rs.getTimestamp("linked_at").toInstant()
                                        : null,
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("updated_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.ServiceBoundaryExport> loadServiceBoundaries(
            MapSqlParameterSource params) {
        long total = countTable("service_boundaries", params.getValue("tenantId"));
        List<TenantDataExport.ServiceBoundaryExport> items = jdbc.query(
                """
                        SELECT id, organization_unit_id, name, boundary_geojson::text AS boundary_geojson,
                               created_at, updated_at
                        FROM service_boundaries
                        WHERE tenant_id = :tenantId
                        ORDER BY updated_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) -> {
                    try {
                        Map<String, Object> geojson =
                                objectMapper.readValue(rs.getString("boundary_geojson"), JSON_MAP);
                        return new TenantDataExport.ServiceBoundaryExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("organization_unit_id", UUID.class),
                                rs.getString("name"),
                                geojson,
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getTimestamp("updated_at").toInstant());
                    } catch (Exception ex) {
                        throw new IllegalStateException("Failed to parse service boundary GeoJSON", ex);
                    }
                });
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.StoredFileExport> loadStoredFiles(
            MapSqlParameterSource params) {
        long total = countTable("stored_files", params.getValue("tenantId"));
        List<TenantDataExport.StoredFileExport> items = jdbc.query(
                """
                        SELECT id, original_filename, content_type, size_bytes, content_sha256,
                               storage_backend, storage_key, created_at
                        FROM stored_files
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.StoredFileExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("original_filename"),
                                rs.getString("content_type"),
                                rs.getLong("size_bytes"),
                                rs.getString("content_sha256"),
                                rs.getString("storage_backend"),
                                rs.getString("storage_key"),
                                rs.getTimestamp("created_at").toInstant()));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.TelemetryIngestionFailureExport>
            loadTelemetryIngestionFailures(MapSqlParameterSource params) {
        long total = countTable("telemetry_ingestion_failures", params.getValue("tenantId"));
        List<TenantDataExport.TelemetryIngestionFailureExport> items = jdbc.query(
                """
                        SELECT id, device_id, external_device_id, message_id, failure_code, failure_detail,
                               received_at, replay_status, replayed_at, replay_reading_id, discarded_at
                        FROM telemetry_ingestion_failures
                        WHERE tenant_id = :tenantId
                        ORDER BY received_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.TelemetryIngestionFailureExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("device_id", UUID.class),
                                rs.getString("external_device_id"),
                                rs.getString("message_id"),
                                rs.getString("failure_code"),
                                rs.getString("failure_detail"),
                                rs.getTimestamp("received_at").toInstant(),
                                rs.getString("replay_status"),
                                rs.getObject("replayed_at") != null
                                        ? rs.getTimestamp("replayed_at").toInstant()
                                        : null,
                                rs.getObject("replay_reading_id", UUID.class),
                                rs.getObject("discarded_at") != null
                                        ? rs.getTimestamp("discarded_at").toInstant()
                                        : null));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.ManualMeterReadingSubmissionExport>
            loadManualMeterReadingSubmissions(MapSqlParameterSource params) {
        long total = countTable("manual_meter_reading_submissions", params.getValue("tenantId"));
        List<TenantDataExport.ManualMeterReadingSubmissionExport> items = jdbc.query(
                """
                        SELECT id, device_id, meter_reading_id, evidence_storage_uri, evidence_notes,
                               approval_status, submitted_at, reviewed_at, review_notes
                        FROM manual_meter_reading_submissions
                        WHERE tenant_id = :tenantId
                        ORDER BY submitted_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.ManualMeterReadingSubmissionExport(
                                rs.getObject("id", UUID.class),
                                rs.getObject("device_id", UUID.class),
                                rs.getObject("meter_reading_id", UUID.class),
                                rs.getString("evidence_storage_uri"),
                                rs.getString("evidence_notes"),
                                rs.getString("approval_status"),
                                rs.getTimestamp("submitted_at").toInstant(),
                                rs.getObject("reviewed_at") != null
                                        ? rs.getTimestamp("reviewed_at").toInstant()
                                        : null,
                                rs.getString("review_notes")));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.PlatformTenantLifecycleRequestExport>
            loadPlatformTenantLifecycleRequests(MapSqlParameterSource params) {
        long total = countTable("platform_tenant_lifecycle_requests", params.getValue("tenantId"));
        List<TenantDataExport.PlatformTenantLifecycleRequestExport> items = jdbc.query(
                """
                        SELECT id, action, status, created_at, decided_at
                        FROM platform_tenant_lifecycle_requests
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) ->
                        new TenantDataExport.PlatformTenantLifecycleRequestExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("action"),
                                rs.getString("status"),
                                rs.getTimestamp("created_at").toInstant(),
                                rs.getObject("decided_at") != null
                                        ? rs.getTimestamp("decided_at").toInstant()
                                        : null));
        return collection(total, items);
    }

    private TenantDataExport.ExportCollection<TenantDataExport.TenantAuditLogExport> loadTenantAuditLogs(
            MapSqlParameterSource params) {
        long total = countTable("audit_logs", params.getValue("tenantId"));
        List<TenantDataExport.TenantAuditLogExport> items = jdbc.query(
                """
                        SELECT id, action, resource_type, resource_id, organization_unit_id,
                               old_values::text AS old_values, new_values::text AS new_values, created_at
                        FROM audit_logs
                        WHERE tenant_id = :tenantId
                        ORDER BY created_at DESC, id
                        LIMIT :limit
                        """,
                params,
                (rs, rowNum) -> {
                    try {
                        return new TenantDataExport.TenantAuditLogExport(
                                rs.getObject("id", UUID.class),
                                rs.getString("action"),
                                rs.getString("resource_type"),
                                rs.getObject("resource_id", UUID.class),
                                rs.getObject("organization_unit_id", UUID.class),
                                readJsonMap(rs.getString("old_values")),
                                readJsonMap(rs.getString("new_values")),
                                rs.getTimestamp("created_at").toInstant());
                    } catch (Exception e) {
                        throw new IllegalStateException("Failed to map tenant audit log export row", e);
                    }
                });
        return collection(total, items);
    }

    private Map<String, Object> readJsonMap(String json) throws com.fasterxml.jackson.core.JsonProcessingException {
        if (json == null || json.isBlank()) {
            return null;
        }
        return objectMapper.readValue(json, JSON_MAP);
    }

    private Map<String, Long> loadRecordCounts(UUID tenantId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String table :
                List.of(
                        "customers",
                        "customer_accounts",
                        "customer_account_ownership_history",
                        "organization_levels",
                        "organization_units",
                        "organization_level_rules",
                        "tenant_settings",
                        "devices",
                        "device_installations",
                        "device_credentials",
                        "service_connections",
                        "service_connection_organization_assignment_history",
                        "service_connection_service_area_assignment_history",
                        "service_connection_status_history",
                        "service_connection_status_change_requests",
                        "invoices",
                        "invoice_items",
                        "invoice_adjustments",
                        "customer_user_links",
                        "payment_transactions",
                        "payment_refunds",
                        "payment_refund_allocations",
                        "payment_statement_batches",
                        "payment_statement_lines",
                        "payment_reconciliations",
                        "payment_allocations",
                        "financial_ledger_entries",
                        "billing_periods",
                        "billing_bulk_issuance_jobs",
                        "billing_bulk_issuance_job_results",
                        "maintenance_requests",
                        "tariff_plans",
                        "tariff_rules",
                        "support_tickets",
                        "support_ticket_links",
                        "work_orders",
                        "work_order_status_history",
                        "work_order_field_evidence",
                        "work_order_evidence_photos",
                        "work_order_parts_used",
                        "meter_readings",
                        "alerts",
                        "alert_history",
                        "preventive_maintenance_schedules",
                        "meter_reading_corrections",
                        "geographic_asset_location_history",
                        "stock_count_sessions",
                        "stock_count_lines",
                        "support_ticket_status_history",
                        "geographic_assets",
                        "stock_movements",
                        "inventory_items",
                        "stock_locations",
                        "stock_balances",
                        "inventory_serial_units",
                        "service_boundaries",
                        "stored_files",
                        "telemetry_ingestion_failures",
                        "manual_meter_reading_submissions",
                        "platform_tenant_lifecycle_requests",
                        "audit_logs")) {
            counts.put(table, countTable(table, tenantId));
        }
        return counts;
    }

    private long countTable(String table, Object tenantId) {
        String sql = "SELECT count(*) FROM " + table + " WHERE tenant_id = :tenantId";
        Long count = jdbc.queryForObject(sql, new MapSqlParameterSource("tenantId", tenantId), Long.class);
        return count == null ? 0L : count;
    }

    private static <T> TenantDataExport.ExportCollection<T> collection(long total, List<T> items) {
        int exported = items.size();
        boolean truncated = total > exported;
        return new TenantDataExport.ExportCollection<>((int) total, exported, truncated, items);
    }
}
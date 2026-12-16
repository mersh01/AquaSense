package com.aquasense.reporting.application;

import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ReportingDashboardService {

    private static final UUID DEV_PLACEHOLDER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final NamedParameterJdbcTemplate jdbc;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator orgAccessEvaluator;
    private final UserIdentityApi userIdentityApi;
    private final TenantQueryApi tenantQueryApi;

    public ReportingDashboardService(
            NamedParameterJdbcTemplate jdbc,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator orgAccessEvaluator,
            UserIdentityApi userIdentityApi,
            TenantQueryApi tenantQueryApi) {
        this.jdbc = jdbc;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.orgAccessEvaluator = orgAccessEvaluator;
        this.userIdentityApi = userIdentityApi;
        this.tenantQueryApi = tenantQueryApi;
    }

    @Transactional(readOnly = true)
    public List<ReportingMetricCatalog.MetricDefinition> listMetricDefinitions() {
        return ReportingMetricCatalog.operationalIndicators();
    }

    @Transactional(readOnly = true)
    public OperationalIndicators getIndicators(UUID organizationUnitId) {
        UUID tenantId = TenantContext.requireTenantId();
        List<UUID> unitIds = null;
        if (organizationUnitId != null) {
            orgAccessEvaluator.assertCanRead(resolveCurrentUserId(), tenantId, organizationUnitId);
            unitIds = organizationHierarchyApi.collectSelfAndDescendantUnitIds(tenantId, organizationUnitId);
        }

        MapSqlParameterSource params = new MapSqlParameterSource().addValue("tenantId", tenantId);
        if (unitIds != null) {
            params.addValue("unitIds", unitIds);
        }

        long totalCustomers = unitIds == null
                ? queryLong("SELECT COUNT(*) FROM customers WHERE tenant_id = :tenantId", params)
                : queryLong(
                        """
                        SELECT COUNT(DISTINCT customer_id) FROM service_connections
                        WHERE tenant_id = :tenantId AND organization_unit_id IN (:unitIds)
                        """,
                        params);

        String connFilter = unitIds == null ? "" : " AND organization_unit_id IN (:unitIds)";
        long totalConnections = queryLong(
                "SELECT COUNT(*) FROM service_connections WHERE tenant_id = :tenantId" + connFilter, params);
        long activeConnections = queryLong(
                "SELECT COUNT(*) FROM service_connections WHERE tenant_id = :tenantId AND status = 'ACTIVE'"
                        + connFilter,
                params);

        long installedMeters = unitIds == null
                ? queryLong(
                        """
                        SELECT COUNT(*) FROM device_installations
                        WHERE tenant_id = :tenantId AND installation_status = 'ACTIVE'
                        """,
                        params)
                : queryLong(
                        """
                        SELECT COUNT(*) FROM device_installations di
                        INNER JOIN service_connections sc ON sc.id = di.service_connection_id AND sc.tenant_id = di.tenant_id
                        WHERE di.tenant_id = :tenantId AND di.installation_status = 'ACTIVE'
                          AND sc.organization_unit_id IN (:unitIds)
                        """,
                        params);

        long totalMeters = unitIds == null
                ? queryLong("SELECT COUNT(*) FROM devices WHERE tenant_id = :tenantId", params)
                : installedMeters;

        String invoiceScopeJoin = unitIds == null
                ? ""
                : " INNER JOIN service_connections sc ON sc.id = i.service_connection_id AND sc.tenant_id = i.tenant_id ";
        String invoiceScopeWhere = unitIds == null ? "" : " AND sc.organization_unit_id IN (:unitIds) ";

        BillingAggregate billing = jdbc.queryForObject(
                "SELECT COUNT(*) AS cnt, "
                        + "COALESCE(SUM(i.billable_consumption), 0) AS billed_vol, "
                        + "COALESCE(SUM(i.total_amount), 0) AS total_billed, "
                        + "COALESCE(SUM(i.paid_amount), 0) AS total_paid "
                        + "FROM invoices i "
                        + invoiceScopeJoin
                        + "WHERE i.tenant_id = :tenantId AND i.status = 'ISSUED'"
                        + invoiceScopeWhere,
                params,
                (rs, rowNum) -> new BillingAggregate(
                        rs.getLong("cnt"),
                        rs.getBigDecimal("billed_vol"),
                        rs.getBigDecimal("total_billed"),
                        rs.getBigDecimal("total_paid")));

        long openAlerts = unitIds == null
                ? queryLong(
                        "SELECT COUNT(*) FROM alerts WHERE tenant_id = :tenantId AND status <> 'RESOLVED'",
                        params)
                : queryLong(
                        """
                        SELECT COUNT(*) FROM alerts
                        WHERE tenant_id = :tenantId AND status <> 'RESOLVED'
                          AND organization_unit_id IN (:unitIds)
                        """,
                        params);

        BigDecimal billed = billing != null ? billing.totalBilled() : BigDecimal.ZERO;
        BigDecimal paid = billing != null ? billing.totalPaid() : BigDecimal.ZERO;

        String currencyCode = tenantQueryApi.getCurrencyCode(tenantId);
        String coverageScope = organizationUnitId == null ? "TENANT" : "ORGANIZATION_SUBTREE";
        String coverageDescription = organizationUnitId == null
                ? "All organization units in the active tenant"
                : "Selected organization unit and its descendants";
        Instant computedAt = Instant.now();

        return new OperationalIndicators(
                tenantId,
                organizationUnitId,
                totalCustomers,
                totalConnections,
                activeConnections,
                totalMeters,
                installedMeters,
                billing != null ? billing.billedConsumption() : BigDecimal.ZERO,
                billing != null ? billing.issuedInvoiceCount() : 0L,
                billed,
                paid,
                billed.subtract(paid),
                openAlerts,
                computedAt,
                coverageScope,
                coverageDescription,
                "m3",
                currencyCode,
                ReportingMetricCatalog.operationalIndicators());
    }

    private long queryLong(String sql, MapSqlParameterSource params) {
        Long value = jdbc.queryForObject(sql, params, Long.class);
        return value != null ? value : 0L;
    }

    private UUID resolveCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return DEV_PLACEHOLDER;
        }
        return userIdentityApi
                .resolveUserIdFromAuthenticationPrincipal(authentication.getName())
                .orElse(DEV_PLACEHOLDER);
    }

    private record BillingAggregate(
            long issuedInvoiceCount,
            BigDecimal billedConsumption,
            BigDecimal totalBilled,
            BigDecimal totalPaid) {}

    public record OperationalIndicators(
            UUID tenantId,
            UUID organizationUnitId,
            long totalCustomers,
            long totalConnections,
            long activeConnections,
            long totalMeters,
            long installedMeters,
            BigDecimal billedConsumption,
            long issuedInvoiceCount,
            BigDecimal totalBilledAmount,
            BigDecimal totalPaidAmount,
            BigDecimal outstandingBilledAmount,
            long openAlertCount,
            Instant computedAt,
            String coverageScope,
            String coverageDescription,
            String consumptionUnit,
            String currencyCode,
            List<ReportingMetricCatalog.MetricDefinition> metricDefinitions) {}
}

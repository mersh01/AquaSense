package com.aquasense.reporting.application;

import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.platform.api.TenantSummary;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class NationalReportingService {

    private final TenantQueryApi tenantQueryApi;
    private final ReportingDashboardService reportingDashboardService;

    public NationalReportingService(
            TenantQueryApi tenantQueryApi, ReportingDashboardService reportingDashboardService) {
        this.tenantQueryApi = tenantQueryApi;
        this.reportingDashboardService = reportingDashboardService;
    }

    @Transactional(readOnly = true)
    public NationalIndicatorsReport getNationalIndicators() {
        List<TenantSummary> participants =
                tenantQueryApi.listActiveNationalReportingParticipants();
        List<TenantIndicatorRow> rows = new ArrayList<>();
        NationalTotals totals = NationalTotals.zero();

        for (TenantSummary tenant : participants) {
            TenantContext.setTenantId(tenant.id());
            try {
                ReportingDashboardService.OperationalIndicators indicators =
                        reportingDashboardService.getIndicators(null);
                rows.add(new TenantIndicatorRow(
                        tenant.id(),
                        tenant.code(),
                        tenant.name(),
                        indicators.totalCustomers(),
                        indicators.totalConnections(),
                        indicators.activeConnections(),
                        indicators.installedMeters(),
                        indicators.issuedInvoiceCount(),
                        indicators.totalBilledAmount(),
                        indicators.totalPaidAmount(),
                        indicators.outstandingBilledAmount(),
                        indicators.openAlertCount()));
                totals = totals.add(indicators);
            } finally {
                TenantContext.clear();
            }
        }
        rows.sort(Comparator.comparing(TenantIndicatorRow::tenantCode));
        Instant computedAt = Instant.now();
        return new NationalIndicatorsReport(
                computedAt,
                participants.size(),
                totals,
                List.copyOf(rows),
                "NATIONAL_PARTICIPANTS",
                "Active tenants with national_reporting_participant=true; per-tenant queries use tenant RLS context",
                "m3",
                "TENANT_LOCAL",
                "Financial totals are summed in each tenant currency without FX conversion",
                ReportingMetricCatalog.operationalIndicators());
    }

    public record NationalIndicatorsReport(
            Instant computedAt,
            int participatingTenantCount,
            NationalTotals totals,
            List<TenantIndicatorRow> tenants,
            String coverageScope,
            String coverageDescription,
            String consumptionUnit,
            String currencyCode,
            String currencyNote,
            List<ReportingMetricCatalog.MetricDefinition> metricDefinitions) {}

    public record TenantIndicatorRow(
            UUID tenantId,
            String tenantCode,
            String tenantName,
            long totalCustomers,
            long totalConnections,
            long activeConnections,
            long installedMeters,
            long issuedInvoiceCount,
            BigDecimal totalBilledAmount,
            BigDecimal totalPaidAmount,
            BigDecimal outstandingBilledAmount,
            long openAlertCount) {}

    public record NationalTotals(
            long totalCustomers,
            long totalConnections,
            long activeConnections,
            long installedMeters,
            long issuedInvoiceCount,
            BigDecimal totalBilledAmount,
            BigDecimal totalPaidAmount,
            BigDecimal outstandingBilledAmount,
            long openAlertCount) {

        static NationalTotals zero() {
            return new NationalTotals(0, 0, 0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0);
        }

        NationalTotals add(ReportingDashboardService.OperationalIndicators indicators) {
            return new NationalTotals(
                    totalCustomers + indicators.totalCustomers(),
                    totalConnections + indicators.totalConnections(),
                    activeConnections + indicators.activeConnections(),
                    installedMeters + indicators.installedMeters(),
                    issuedInvoiceCount + indicators.issuedInvoiceCount(),
                    totalBilledAmount.add(indicators.totalBilledAmount()),
                    totalPaidAmount.add(indicators.totalPaidAmount()),
                    outstandingBilledAmount.add(indicators.outstandingBilledAmount()),
                    openAlertCount + indicators.openAlertCount());
        }
    }
}
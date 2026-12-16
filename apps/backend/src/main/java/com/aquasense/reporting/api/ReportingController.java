package com.aquasense.reporting.api;

import com.aquasense.reporting.application.NationalReportingService;
import com.aquasense.reporting.application.ReportingDashboardService;
import com.aquasense.reporting.application.ReportingMetricCatalog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportingController {

    private final ReportingDashboardService reportingDashboardService;
    private final NationalReportingService nationalReportingService;

    public ReportingController(
            ReportingDashboardService reportingDashboardService,
            NationalReportingService nationalReportingService) {
        this.reportingDashboardService = reportingDashboardService;
        this.nationalReportingService = nationalReportingService;
    }

    @GetMapping("/indicators")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"report.dashboard.read\")")
    ReportingDashboardService.OperationalIndicators indicators(
            @RequestParam(required = false) UUID organizationUnitId) {
        return reportingDashboardService.getIndicators(organizationUnitId);
    }

    @GetMapping("/metric-definitions")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"report.dashboard.read\")")
    java.util.List<ReportingMetricCatalog.MetricDefinition> metricDefinitions() {
        return reportingDashboardService.listMetricDefinitions();
    }

    @GetMapping("/national-indicators")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"report.national.read\")")
    NationalReportingService.NationalIndicatorsReport nationalIndicators() {
        return nationalReportingService.getNationalIndicators();
    }
}

package com.aquasense.reporting.api;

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

    public ReportingController(ReportingDashboardService reportingDashboardService) {
        this.reportingDashboardService = reportingDashboardService;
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
}

package com.aquasense.reporting.application;

import java.util.List;

/** Canonical definitions for operational dashboard metrics (FR-REP-005). */
public final class ReportingMetricCatalog {

    public record MetricDefinition(
            String code, String label, String description, String unit, String dataSource) {}

    private ReportingMetricCatalog() {}

    public static List<MetricDefinition> operationalIndicators() {
        return List.of(
                new MetricDefinition(
                        "totalCustomers",
                        "Customers",
                        "Distinct customers with at least one service connection in scope.",
                        "count",
                        "customers / service_connections"),
                new MetricDefinition(
                        "totalConnections",
                        "Service connections",
                        "All service connections in organizational scope.",
                        "count",
                        "service_connections"),
                new MetricDefinition(
                        "activeConnections",
                        "Active connections",
                        "Service connections with status ACTIVE in scope.",
                        "count",
                        "service_connections"),
                new MetricDefinition(
                        "totalMeters",
                        "Registered meters",
                        "Device registry rows in scope (installed count when org-scoped).",
                        "count",
                        "devices / device_installations"),
                new MetricDefinition(
                        "installedMeters",
                        "Installed meters",
                        "Devices with an ACTIVE installation in scope.",
                        "count",
                        "device_installations"),
                new MetricDefinition(
                        "billedConsumption",
                        "Billed consumption",
                        "Sum of billable consumption on ISSUED invoices in scope.",
                        "m3",
                        "invoices.billable_consumption"),
                new MetricDefinition(
                        "issuedInvoiceCount",
                        "Issued invoices",
                        "Count of invoices with status ISSUED in scope.",
                        "count",
                        "invoices"),
                new MetricDefinition(
                        "totalBilledAmount",
                        "Total billed",
                        "Sum of invoice total_amount for ISSUED invoices in tenant currency.",
                        "currency",
                        "invoices.total_amount"),
                new MetricDefinition(
                        "totalPaidAmount",
                        "Total paid",
                        "Sum of paid_amount on ISSUED invoices in scope.",
                        "currency",
                        "invoices.paid_amount"),
                new MetricDefinition(
                        "outstandingBilledAmount",
                        "Outstanding",
                        "Total billed minus paid on ISSUED invoices (adjustments not included in this snapshot).",
                        "currency",
                        "derived"),
                new MetricDefinition(
                        "openAlertCount",
                        "Open alerts",
                        "Alerts not in RESOLVED status in scope.",
                        "count",
                        "alerts"));
    }
}
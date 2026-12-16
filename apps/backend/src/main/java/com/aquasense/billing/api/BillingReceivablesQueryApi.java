package com.aquasense.billing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface BillingReceivablesQueryApi {

    /**
     * @param serviceConnectionIds when non-null, limits to these connections (empty set yields no open invoices)
     */
    ReceivablesAgingReport summarizeAging(
            UUID tenantId, UUID customerId, Set<UUID> serviceConnectionIds, LocalDate asOfDate);

    ReceivablesAgingReport summarizeAgingForOrganizationUnit(
            UUID tenantId, UUID organizationUnitId, UUID customerId, LocalDate asOfDate);

    OrganizationAgingBreakdown organizationAgingBreakdown(
            UUID tenantId, UUID parentOrganizationUnitId, UUID customerId, LocalDate asOfDate);

  /** Resolves org subtree scope for payment collections and similar callers. */
    OrganizationReceivablesScope resolveOrganizationReceivablesScope(UUID organizationUnitId);

    record OrganizationReceivablesScope(
            UUID organizationUnitId, Set<UUID> serviceConnectionIds, Set<UUID> customerIds) {

        public boolean tenantWide() {
            return organizationUnitId == null;
        }
    }

    record ReceivablesAgingReport(
            LocalDate asOfDate,
            String currencyCode,
            int openInvoiceCount,
            BigDecimal totalOutstanding,
            AgingBucketTotals buckets) {}

    record AgingBucketTotals(
            BigDecimal current,
            BigDecimal days1To30,
            BigDecimal days31To60,
            BigDecimal days61To90,
            BigDecimal daysOver90) {}

    record OrganizationAgingRow(UUID organizationUnitId, ReceivablesAgingReport aging) {}

    record OrganizationAgingBreakdown(UUID parentOrganizationUnitId, List<OrganizationAgingRow> rows) {}
}
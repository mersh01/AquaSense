package com.aquasense.billing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public interface BillingReceivablesQueryApi {

    ReceivablesAgingReport summarizeAging(UUID tenantId, UUID customerId, LocalDate asOfDate);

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
}
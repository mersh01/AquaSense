package com.aquasense.billing.api;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface BillingInvoiceQueryApi {

    Optional<InvoiceLinkRef> findInvoice(UUID tenantId, UUID invoiceId);

    Page<CustomerInvoiceSummary> listIssuedInvoicesForCustomer(UUID tenantId, UUID customerId, Pageable pageable);

    Optional<CustomerInvoiceDetail> findIssuedInvoiceForCustomer(UUID tenantId, UUID customerId, UUID invoiceId);

    Map<UUID, String> invoiceNumbers(UUID tenantId, Collection<UUID> invoiceIds);

    record InvoiceLinkRef(
            UUID id,
            UUID customerId,
            UUID serviceConnectionId,
            String invoiceNumber,
            String status) {}

    record CustomerInvoiceSummary(
            UUID id,
            UUID serviceConnectionId,
            String invoiceNumber,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceDue,
            String currencyCode,
            String status,
            BigDecimal billableConsumption,
            String consumptionUnit,
            Instant measuredFrom,
            Instant measuredTo,
            Instant createdAt) {}

    record CustomerInvoiceDetail(
            UUID id,
            UUID serviceConnectionId,
            UUID billingPeriodId,
            String invoiceNumber,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal vatRatePercent,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceDue,
            String currencyCode,
            String status,
            String tariffCode,
            String tariffName,
            String consumptionUnit,
            BigDecimal billableConsumption,
            Instant measuredFrom,
            Instant measuredTo,
            Instant createdAt,
            List<CustomerInvoiceItem> items) {}

    record CustomerInvoiceItem(
            int lineNumber,
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal amount,
            String itemType) {}
}
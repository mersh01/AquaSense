package com.aquasense.billing.application;

import com.aquasense.billing.api.UnknownInvoiceException;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
public class BillingInvoiceCancellationService {

    public static final String STATUS_CANCELLED = "CANCELLED";

    private final InvoiceRepository invoiceRepository;

    public BillingInvoiceCancellationService(InvoiceRepository invoiceRepository) {
        this.invoiceRepository = invoiceRepository;
    }

    @Transactional
    public InvoiceEntity cancel(UUID invoiceId, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        InvoiceEntity invoice = invoiceRepository
                .findByTenantIdAndId(tenantId, invoiceId)
                .orElseThrow(() -> new UnknownInvoiceException(invoiceId));
        if (STATUS_CANCELLED.equals(invoice.getStatus())) {
            throw new InvoiceAlreadyCancelledException(invoiceId);
        }
        if (!BillingInvoiceIssueService.STATUS_ISSUED.equals(invoice.getStatus())) {
            throw new IllegalArgumentException("Only issued invoices can be cancelled");
        }
        if (invoice.getPaidAmount().compareTo(BigDecimal.ZERO) > 0) {
            throw new InvoiceHasPaymentsException(invoiceId);
        }
        String trimmedReason = reason != null ? reason.trim() : "";
        if (trimmedReason.isEmpty()) {
            throw new IllegalArgumentException("cancellation reason is required");
        }
        if (trimmedReason.length() > 500) {
            throw new IllegalArgumentException("cancellation reason must be at most 500 characters");
        }
        invoice.setStatus(STATUS_CANCELLED);
        invoice.setCancelledAt(Instant.now());
        invoice.setCancellationReason(trimmedReason);
        return invoiceRepository.save(invoice);
    }
}
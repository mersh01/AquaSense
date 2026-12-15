package com.aquasense.billing.application;

import com.aquasense.billing.api.UnknownInvoiceException;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentEntity;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentRepository;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class BillingInvoiceAdjustmentService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceAdjustmentRepository adjustmentRepository;
    private final BillingAccessContext billingAccessContext;

    public BillingInvoiceAdjustmentService(
            InvoiceRepository invoiceRepository,
            InvoiceAdjustmentRepository adjustmentRepository,
            BillingAccessContext billingAccessContext) {
        this.invoiceRepository = invoiceRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.billingAccessContext = billingAccessContext;
    }

    @Transactional
    public InvoiceAdjustmentEntity apply(
            UUID invoiceId, String adjustmentType, BigDecimal amount, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        InvoiceEntity invoice = invoiceRepository
                .findByTenantIdAndId(tenantId, invoiceId)
                .orElseThrow(() -> new UnknownInvoiceException(invoiceId));
        if (!BillingInvoiceIssueService.STATUS_ISSUED.equals(invoice.getStatus())) {
            throw new InvoiceNotAdjustableException(invoiceId);
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (!InvoiceAdjustmentEntity.TYPE_CREDIT.equals(adjustmentType)
                && !InvoiceAdjustmentEntity.TYPE_DEBIT.equals(adjustmentType)) {
            throw new IllegalArgumentException("adjustmentType must be CREDIT or DEBIT");
        }
        String trimmedReason = reason != null ? reason.trim() : "";
        if (trimmedReason.isEmpty()) {
            throw new IllegalArgumentException("reason is required");
        }
        if (trimmedReason.length() > 500) {
            throw new IllegalArgumentException("reason must be at most 500 characters");
        }

        InvoiceAdjustmentEntity adjustment = new InvoiceAdjustmentEntity();
        adjustment.setTenantId(tenantId);
        adjustment.setInvoiceId(invoiceId);
        adjustment.setAdjustmentType(adjustmentType);
        adjustment.setAmount(amount);
        adjustment.setReason(trimmedReason);
        adjustment.setCreatedByUserId(billingAccessContext.requireUserId(tenantId));
        return adjustmentRepository.save(adjustment);
    }

    @Transactional(readOnly = true)
    public List<InvoiceAdjustmentEntity> listForInvoice(UUID invoiceId) {
        UUID tenantId = TenantContext.requireTenantId();
        invoiceRepository
                .findByTenantIdAndId(tenantId, invoiceId)
                .orElseThrow(() -> new UnknownInvoiceException(invoiceId));
        return adjustmentRepository.findByTenantIdAndInvoiceIdOrderByCreatedAtAsc(tenantId, invoiceId);
    }

    public static BigDecimal computeBalanceDue(
            InvoiceEntity invoice, List<InvoiceAdjustmentEntity> adjustments) {
        BigDecimal credits = BigDecimal.ZERO;
        BigDecimal debits = BigDecimal.ZERO;
        for (InvoiceAdjustmentEntity adjustment : adjustments) {
            if (InvoiceAdjustmentEntity.TYPE_CREDIT.equals(adjustment.getAdjustmentType())) {
                credits = credits.add(adjustment.getAmount());
            } else {
                debits = debits.add(adjustment.getAmount());
            }
        }
        return invoice
                .getTotalAmount()
                .subtract(invoice.getPaidAmount())
                .subtract(credits)
                .add(debits);
    }
}
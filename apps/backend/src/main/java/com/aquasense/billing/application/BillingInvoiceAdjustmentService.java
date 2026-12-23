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
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class BillingInvoiceAdjustmentService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceAdjustmentRepository adjustmentRepository;
    private final BillingAccessContext billingAccessContext;
    private final BillingAdjustmentPolicyService billingAdjustmentPolicyService;

    public BillingInvoiceAdjustmentService(
            InvoiceRepository invoiceRepository,
            InvoiceAdjustmentRepository adjustmentRepository,
            BillingAccessContext billingAccessContext,
            BillingAdjustmentPolicyService billingAdjustmentPolicyService) {
        this.invoiceRepository = invoiceRepository;
        this.adjustmentRepository = adjustmentRepository;
        this.billingAccessContext = billingAccessContext;
        this.billingAdjustmentPolicyService = billingAdjustmentPolicyService;
    }

    @Transactional
    public InvoiceAdjustmentEntity apply(
            UUID invoiceId, String adjustmentType, BigDecimal amount, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        InvoiceEntity invoice = invoiceRepository
                .findByTenantIdAndIdForUpdate(tenantId, invoiceId)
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

        UUID createdBy = billingAccessContext.requireUserId(tenantId);
        boolean requiresApproval = billingAdjustmentPolicyService.requiresApproval(tenantId);

        InvoiceAdjustmentEntity adjustment = new InvoiceAdjustmentEntity();
        adjustment.setTenantId(tenantId);
        adjustment.setInvoiceId(invoiceId);
        adjustment.setAdjustmentType(adjustmentType);
        adjustment.setAmount(amount);
        adjustment.setReason(trimmedReason);
        adjustment.setCreatedByUserId(createdBy);
        if (requiresApproval) {
            adjustment.setStatus(InvoiceAdjustmentEntity.STATUS_PENDING);
        } else {
            adjustment.setStatus(InvoiceAdjustmentEntity.STATUS_APPLIED);
            adjustment.setApprovedByUserId(createdBy);
            adjustment.setApprovedAt(Instant.now());
        }
        return adjustmentRepository.save(adjustment);
    }

    @Transactional
    public InvoiceAdjustmentEntity approve(UUID invoiceId, UUID adjustmentId) {
        UUID tenantId = TenantContext.requireTenantId();
        invoiceRepository
                .findByTenantIdAndIdForUpdate(tenantId, invoiceId)
                .orElseThrow(() -> new UnknownInvoiceException(invoiceId));
        InvoiceAdjustmentEntity adjustment = adjustmentRepository
                .findByTenantIdAndId(tenantId, adjustmentId)
                .orElseThrow(() -> new UnknownInvoiceAdjustmentException(adjustmentId));
        if (!adjustment.getInvoiceId().equals(invoiceId)) {
            throw new UnknownInvoiceAdjustmentException(adjustmentId);
        }
        if (!InvoiceAdjustmentEntity.STATUS_PENDING.equals(adjustment.getStatus())) {
            throw new InvoiceAdjustmentNotPendingException(adjustmentId);
        }
        UUID approverId = billingAccessContext.requireUserId(tenantId);
        if (approverId.equals(adjustment.getCreatedByUserId())) {
            throw new InvoiceAdjustmentSelfApprovalException();
        }
        adjustment.setStatus(InvoiceAdjustmentEntity.STATUS_APPLIED);
        adjustment.setApprovedByUserId(approverId);
        adjustment.setApprovedAt(Instant.now());
        return adjustment;
    }

    @Transactional
    public InvoiceAdjustmentEntity reject(UUID invoiceId, UUID adjustmentId, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        invoiceRepository
                .findByTenantIdAndId(tenantId, invoiceId)
                .orElseThrow(() -> new UnknownInvoiceException(invoiceId));
        InvoiceAdjustmentEntity adjustment = adjustmentRepository
                .findByTenantIdAndId(tenantId, adjustmentId)
                .orElseThrow(() -> new UnknownInvoiceAdjustmentException(adjustmentId));
        if (!adjustment.getInvoiceId().equals(invoiceId)) {
            throw new UnknownInvoiceAdjustmentException(adjustmentId);
        }
        if (!InvoiceAdjustmentEntity.STATUS_PENDING.equals(adjustment.getStatus())) {
            throw new InvoiceAdjustmentNotPendingException(adjustmentId);
        }
        String trimmedReason = reason != null ? reason.trim() : "";
        if (trimmedReason.isEmpty()) {
            throw new IllegalArgumentException("reason is required");
        }
        if (trimmedReason.length() > 500) {
            throw new IllegalArgumentException("reason must be at most 500 characters");
        }
        adjustment.setStatus(InvoiceAdjustmentEntity.STATUS_REJECTED);
        adjustment.setRejectedByUserId(billingAccessContext.requireUserId(tenantId));
        adjustment.setRejectedAt(Instant.now());
        adjustment.setRejectionReason(trimmedReason);
        return adjustment;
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
            if (!InvoiceAdjustmentEntity.STATUS_APPLIED.equals(adjustment.getStatus())) {
                continue;
            }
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
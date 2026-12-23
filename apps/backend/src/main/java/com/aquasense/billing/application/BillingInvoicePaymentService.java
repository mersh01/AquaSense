package com.aquasense.billing.application;

import com.aquasense.billing.api.BillingInvoicePaymentApi;
import com.aquasense.billing.api.InvoiceAllocationExceedsBalanceDueException;
import com.aquasense.billing.api.InvoicePaidAmountReversalExceedsException;
import com.aquasense.billing.api.InvoiceNotPayableForPaymentException;
import com.aquasense.billing.api.UnknownInvoiceException;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentEntity;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentRepository;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class BillingInvoicePaymentService implements BillingInvoicePaymentApi {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceAdjustmentRepository adjustmentRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public BillingInvoicePaymentService(
            InvoiceRepository invoiceRepository, InvoiceAdjustmentRepository adjustmentRepository) {
        this.invoiceRepository = invoiceRepository;
        this.adjustmentRepository = adjustmentRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public InvoicePaymentView requireAllocatableInvoice(UUID tenantId, UUID invoiceId) {
        InvoiceEntity invoice = invoiceRepository
                .findByTenantIdAndId(tenantId, invoiceId)
                .orElseThrow(() -> new UnknownInvoiceException(invoiceId));
        if (!BillingInvoiceIssueService.STATUS_ISSUED.equals(invoice.getStatus())) {
            throw new InvoiceNotPayableForPaymentException(invoiceId);
        }
        List<InvoiceAdjustmentEntity> adjustments =
                adjustmentRepository.findByTenantIdAndInvoiceIdOrderByCreatedAtAsc(tenantId, invoiceId);
        BigDecimal balanceDue = BillingInvoiceAdjustmentService.computeBalanceDue(invoice, adjustments);
        return new InvoicePaymentView(
                invoice.getId(),
                invoice.getCustomerId(),
                invoice.getCurrencyCode(),
                invoice.getStatus(),
                balanceDue);
    }

    @Override
    @Transactional
    public void applyPaymentAllocation(
            UUID tenantId,
            UUID invoiceId,
            UUID customerId,
            String currencyCode,
            BigDecimal allocatedAmount) {
        if (allocatedAmount == null || allocatedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("allocatedAmount must be positive");
        }
        if (customerId == null) {
            throw new IllegalArgumentException("customerId is required");
        }
        if (currencyCode == null || currencyCode.isBlank()) {
            throw new IllegalArgumentException("currencyCode is required");
        }
        InvoiceEntity invoice = requireIssuedInvoiceForUpdate(tenantId, invoiceId);
        if (!customerId.equals(invoice.getCustomerId())) {
            throw new IllegalArgumentException("Invoice customer does not match payment customer");
        }
        if (!currencyCode.equalsIgnoreCase(invoice.getCurrencyCode())) {
            throw new IllegalArgumentException("Invoice currency does not match payment currency");
        }
        List<InvoiceAdjustmentEntity> adjustments =
                adjustmentRepository.findByTenantIdAndInvoiceIdOrderByCreatedAtAsc(tenantId, invoiceId);
        BigDecimal balanceDue = BillingInvoiceAdjustmentService.computeBalanceDue(invoice, adjustments);
        if (allocatedAmount.compareTo(balanceDue) > 0) {
            throw new InvoiceAllocationExceedsBalanceDueException(invoiceId, balanceDue);
        }
        invoice.setPaidAmount(invoice.getPaidAmount().add(allocatedAmount));
        invoiceRepository.save(invoice);
    }

    @Override
    @Transactional
    public void reversePaymentAllocation(UUID tenantId, UUID invoiceId, BigDecimal reversedAmount) {
        if (reversedAmount == null || reversedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("reversedAmount must be positive");
        }
        InvoiceEntity invoice = requireIssuedInvoiceForUpdate(tenantId, invoiceId);
        if (reversedAmount.compareTo(invoice.getPaidAmount()) > 0) {
            throw new InvoicePaidAmountReversalExceedsException(invoiceId, invoice.getPaidAmount());
        }
        invoice.setPaidAmount(invoice.getPaidAmount().subtract(reversedAmount));
        invoiceRepository.save(invoice);
    }

    private InvoiceEntity requireIssuedInvoiceForUpdate(UUID tenantId, UUID invoiceId) {
        InvoiceEntity invoice = invoiceRepository
                .findByTenantIdAndIdForUpdate(tenantId, invoiceId)
                .orElseThrow(() -> new UnknownInvoiceException(invoiceId));
        if (!BillingInvoiceIssueService.STATUS_ISSUED.equals(invoice.getStatus())) {
            throw new InvoiceNotPayableForPaymentException(invoiceId);
        }
        refreshLockedInvoice(invoice);
        return invoice;
    }

    private void refreshLockedInvoice(InvoiceEntity invoice) {
        entityManager.refresh(invoice, LockModeType.PESSIMISTIC_WRITE);
    }
}
package com.aquasense.payment.application;

import com.aquasense.billing.api.BillingInvoicePaymentApi;
import com.aquasense.payment.infrastructure.PaymentAllocationEntity;
import com.aquasense.payment.infrastructure.PaymentAllocationRepository;
import com.aquasense.payment.infrastructure.PaymentRefundAllocationRepository;
import com.aquasense.payment.infrastructure.PaymentRefundRepository;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentAllocationService {

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final PaymentRefundRepository paymentRefundRepository;
    private final PaymentRefundAllocationRepository paymentRefundAllocationRepository;
    private final BillingInvoicePaymentApi billingInvoicePaymentApi;
    private final ManualPaymentRecordingService manualPaymentRecordingService;

    public PaymentAllocationService(
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            PaymentRefundRepository paymentRefundRepository,
            PaymentRefundAllocationRepository paymentRefundAllocationRepository,
            BillingInvoicePaymentApi billingInvoicePaymentApi,
            ManualPaymentRecordingService manualPaymentRecordingService) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.paymentRefundRepository = paymentRefundRepository;
        this.paymentRefundAllocationRepository = paymentRefundAllocationRepository;
        this.billingInvoicePaymentApi = billingInvoicePaymentApi;
        this.manualPaymentRecordingService = manualPaymentRecordingService;
    }

    @Transactional
    public ManualPaymentRecordingService.RecordedPayment allocateUnapplied(
            UUID paymentId, UUID invoiceId, BigDecimal allocatedAmount) {
        UUID tenantId = TenantContext.requireTenantId();
        if (allocatedAmount == null || allocatedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("allocatedAmount must be positive");
        }

        PaymentTransactionEntity payment = paymentTransactionRepository
                .findByTenantIdAndIdForUpdate(tenantId, paymentId)
                .orElseThrow(() -> new UnknownPaymentTransactionException(paymentId));
        if (!PaymentTransactionEntity.STATUS_VERIFIED.equals(payment.getStatus())) {
            throw new IllegalArgumentException("Only verified payments accept allocations");
        }

        BigDecimal unappliedAmount = computeUnappliedAmount(tenantId, payment);
        if (allocatedAmount.compareTo(unappliedAmount) > 0) {
            throw new PaymentUnappliedBalanceException(paymentId, unappliedAmount);
        }

        try {
            billingInvoicePaymentApi.applyPaymentAllocation(
                    tenantId,
                    invoiceId,
                    payment.getCustomerId(),
                    payment.getCurrencyCode(),
                    allocatedAmount);
        } catch (IllegalArgumentException ex) {
            if ("Invoice customer does not match payment customer".equals(ex.getMessage())) {
                throw InvalidPaymentAllocationException.customerMismatch();
            }
            if ("Invoice currency does not match payment currency".equals(ex.getMessage())) {
                throw InvalidPaymentAllocationException.currencyMismatch();
            }
            throw ex;
        }

        PaymentAllocationEntity row = new PaymentAllocationEntity();
        row.setTenantId(tenantId);
        row.setPaymentTransactionId(paymentId);
        row.setInvoiceId(invoiceId);
        row.setAllocatedAmount(allocatedAmount);
        paymentAllocationRepository.save(row);

        return manualPaymentRecordingService.get(paymentId);
    }

    private BigDecimal computeUnappliedAmount(UUID tenantId, PaymentTransactionEntity payment) {
        List<PaymentAllocationEntity> allocations =
                paymentAllocationRepository.findByTenantIdAndPaymentTransactionIdOrderByCreatedAtAsc(
                        tenantId, payment.getId());
        BigDecimal grossAllocated = allocations.stream()
                .map(PaymentAllocationEntity::getAllocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal completedRefunded = paymentRefundRepository.sumCompletedRefundedAmount(tenantId, payment.getId());
        BigDecimal pendingRefunded = paymentRefundRepository.sumPendingRefundAmount(tenantId, payment.getId());
        BigDecimal completedReversals =
                paymentRefundAllocationRepository.sumCompletedReversedForPayment(tenantId, payment.getId());
        BigDecimal pendingReversals =
                paymentRefundAllocationRepository.sumPendingReversedForPayment(tenantId, payment.getId());
        return PaymentRefundService.computePaymentAmounts(
                        payment,
                        grossAllocated,
                        completedRefunded,
                        pendingRefunded,
                        completedReversals,
                        pendingReversals)
                .unappliedAmount();
    }
}
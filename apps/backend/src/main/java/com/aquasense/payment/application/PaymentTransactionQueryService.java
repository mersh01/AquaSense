package com.aquasense.payment.application;

import com.aquasense.payment.infrastructure.PaymentAllocationRepository;
import com.aquasense.payment.infrastructure.PaymentRefundAllocationRepository;
import com.aquasense.payment.infrastructure.PaymentRefundRepository;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class PaymentTransactionQueryService {

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final PaymentRefundRepository paymentRefundRepository;
    private final PaymentRefundAllocationRepository paymentRefundAllocationRepository;

    public PaymentTransactionQueryService(
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            PaymentRefundRepository paymentRefundRepository,
            PaymentRefundAllocationRepository paymentRefundAllocationRepository) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.paymentRefundRepository = paymentRefundRepository;
        this.paymentRefundAllocationRepository = paymentRefundAllocationRepository;
    }

    @Transactional(readOnly = true)
    public Page<PaymentSummary> list(UUID customerId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        Page<PaymentTransactionEntity> page;
        if (customerId != null) {
            page = paymentTransactionRepository.findByTenantIdAndCustomerIdOrderByCreatedAtDesc(
                    tenantId, customerId, pageable);
        } else {
            page = paymentTransactionRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
        }
        return page.map(entity -> toSummary(tenantId, entity));
    }

    private PaymentSummary toSummary(UUID tenantId, PaymentTransactionEntity payment) {
        BigDecimal grossAllocated =
                paymentAllocationRepository.sumAllocatedAmountByPayment(tenantId, payment.getId());
        BigDecimal totalRefunded = paymentRefundRepository.sumRefundedAmount(tenantId, payment.getId());
        BigDecimal reversedAllocations =
                paymentRefundAllocationRepository.sumReversedForPayment(tenantId, payment.getId());
        BigDecimal netAllocated = grossAllocated.subtract(reversedAllocations);
        BigDecimal unapplied = payment
                .getAmount()
                .subtract(grossAllocated)
                .subtract(totalRefunded.subtract(reversedAllocations));
        return new PaymentSummary(payment, netAllocated, unapplied, totalRefunded);
    }

    public record PaymentSummary(
            PaymentTransactionEntity payment,
            BigDecimal allocatedAmount,
            BigDecimal unappliedAmount,
            BigDecimal refundedAmount) {}
}
package com.aquasense.payment.application;

import com.aquasense.payment.infrastructure.PaymentAllocationRepository;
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

    public PaymentTransactionQueryService(
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentAllocationRepository paymentAllocationRepository) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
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
        BigDecimal allocated = paymentAllocationRepository.sumAllocatedAmountByPayment(tenantId, payment.getId());
        BigDecimal unapplied = payment.getAmount().subtract(allocated);
        return new PaymentSummary(payment, allocated, unapplied);
    }

    public record PaymentSummary(
            PaymentTransactionEntity payment, BigDecimal allocatedAmount, BigDecimal unappliedAmount) {}
}
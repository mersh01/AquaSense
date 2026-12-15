package com.aquasense.payment.application;

import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PaymentTransactionQueryService {

    private final PaymentTransactionRepository paymentTransactionRepository;

    public PaymentTransactionQueryService(PaymentTransactionRepository paymentTransactionRepository) {
        this.paymentTransactionRepository = paymentTransactionRepository;
    }

    @Transactional(readOnly = true)
    public Page<PaymentTransactionEntity> list(UUID customerId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        if (customerId != null) {
            return paymentTransactionRepository.findByTenantIdAndCustomerIdOrderByCreatedAtDesc(
                    tenantId, customerId, pageable);
        }
        return paymentTransactionRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable);
    }
}
package com.aquasense.payment.application;

import com.aquasense.payment.api.CustomerPaymentHistoryApi;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CustomerPaymentHistoryService implements CustomerPaymentHistoryApi {

    private final PaymentTransactionRepository transactions;

    public CustomerPaymentHistoryService(PaymentTransactionRepository transactions) {
        this.transactions = transactions;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Payment> history(UUID customerId, Pageable pageable) {
        return transactions.findByTenantIdAndCustomerIdOrderByCreatedAtDesc(
                        TenantContext.requireTenantId(), customerId, pageable)
                .map(p -> new Payment(
                        p.getId(), p.getProvider(), p.getProviderReference(), p.getAmount(), p.getCurrencyCode(),
                        p.getStatus(), p.getReceivedAt(), p.getVerifiedAt(), p.getCreatedAt()));
    }
}

package com.aquasense.payment.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PaymentReconciliationRepository extends JpaRepository<PaymentReconciliationEntity, UUID> {

    Optional<PaymentReconciliationEntity> findByTenantIdAndPaymentTransactionId(
            UUID tenantId, UUID paymentTransactionId);
}
package com.aquasense.payment.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocationEntity, UUID> {

    List<PaymentAllocationEntity> findByTenantIdAndPaymentTransactionIdOrderByCreatedAtAsc(
            UUID tenantId, UUID paymentTransactionId);
}
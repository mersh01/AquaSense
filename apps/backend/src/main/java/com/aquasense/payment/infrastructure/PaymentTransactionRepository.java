package com.aquasense.payment.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransactionEntity, UUID> {

    Optional<PaymentTransactionEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<PaymentTransactionEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    Optional<PaymentTransactionEntity> findByTenantIdAndProviderAndProviderReference(
            UUID tenantId, String provider, String providerReference);

    Page<PaymentTransactionEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    Page<PaymentTransactionEntity> findByTenantIdAndCustomerIdOrderByCreatedAtDesc(
            UUID tenantId, UUID customerId, Pageable pageable);
}
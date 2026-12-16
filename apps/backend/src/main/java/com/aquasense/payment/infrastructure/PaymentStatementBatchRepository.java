package com.aquasense.payment.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PaymentStatementBatchRepository extends JpaRepository<PaymentStatementBatchEntity, UUID> {

    Optional<PaymentStatementBatchEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<PaymentStatementBatchEntity> findByTenantIdAndProviderAndStatementReference(
            UUID tenantId, String provider, String statementReference);
}
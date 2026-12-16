package com.aquasense.payment.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentStatementLineRepository extends JpaRepository<PaymentStatementLineEntity, UUID> {

    List<PaymentStatementLineEntity> findByTenantIdAndBatchIdOrderByLineNumberAsc(UUID tenantId, UUID batchId);
}
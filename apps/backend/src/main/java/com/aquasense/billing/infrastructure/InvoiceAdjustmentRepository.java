package com.aquasense.billing.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InvoiceAdjustmentRepository extends JpaRepository<InvoiceAdjustmentEntity, UUID> {

    List<InvoiceAdjustmentEntity> findByTenantIdAndInvoiceIdOrderByCreatedAtAsc(UUID tenantId, UUID invoiceId);
}
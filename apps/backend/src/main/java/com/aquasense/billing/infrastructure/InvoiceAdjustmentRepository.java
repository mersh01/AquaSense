package com.aquasense.billing.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceAdjustmentRepository extends JpaRepository<InvoiceAdjustmentEntity, UUID> {

    Optional<InvoiceAdjustmentEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<InvoiceAdjustmentEntity> findByTenantIdAndInvoiceIdOrderByCreatedAtAsc(UUID tenantId, UUID invoiceId);

    List<InvoiceAdjustmentEntity> findByTenantIdAndInvoiceIdIn(UUID tenantId, Collection<UUID> invoiceIds);
}
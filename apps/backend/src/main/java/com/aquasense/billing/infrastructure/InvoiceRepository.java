package com.aquasense.billing.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<InvoiceEntity, UUID> {

    Optional<InvoiceEntity> findByTenantIdAndId(UUID tenantId, UUID invoiceId);

    boolean existsByTenantIdAndBillingPeriodIdAndServiceConnectionId(
            UUID tenantId, UUID billingPeriodId, UUID serviceConnectionId);

    Page<InvoiceEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
}
package com.aquasense.billing.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BillingBulkIssuanceJobResultRepository
        extends JpaRepository<BillingBulkIssuanceJobResultEntity, UUID> {

    Page<BillingBulkIssuanceJobResultEntity> findByTenantIdAndJobIdOrderByServiceConnectionIdAsc(
            UUID tenantId, UUID jobId, Pageable pageable);

    boolean existsByTenantIdAndJobIdAndServiceConnectionId(UUID tenantId, UUID jobId, UUID serviceConnectionId);
}
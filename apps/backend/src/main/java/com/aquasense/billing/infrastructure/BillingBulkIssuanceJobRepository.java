package com.aquasense.billing.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;
import java.util.UUID;

public interface BillingBulkIssuanceJobRepository extends JpaRepository<BillingBulkIssuanceJobEntity, UUID> {

    Optional<BillingBulkIssuanceJobEntity> findByTenantIdAndId(UUID tenantId, UUID jobId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BillingBulkIssuanceJobEntity> findForUpdateByTenantIdAndId(UUID tenantId, UUID jobId);
}
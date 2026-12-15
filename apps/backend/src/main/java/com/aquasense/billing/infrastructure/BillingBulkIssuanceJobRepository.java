package com.aquasense.billing.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BillingBulkIssuanceJobRepository extends JpaRepository<BillingBulkIssuanceJobEntity, UUID> {

    Optional<BillingBulkIssuanceJobEntity> findByTenantIdAndId(UUID tenantId, UUID jobId);
}
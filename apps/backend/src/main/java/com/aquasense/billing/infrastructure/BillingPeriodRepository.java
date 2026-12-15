package com.aquasense.billing.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BillingPeriodRepository extends JpaRepository<BillingPeriodEntity, UUID> {

    Optional<BillingPeriodEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Page<BillingPeriodEntity> findByTenantIdOrderByStartDateDesc(UUID tenantId, Pageable pageable);
}
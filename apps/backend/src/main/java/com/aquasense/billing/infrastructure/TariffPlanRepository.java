package com.aquasense.billing.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TariffPlanRepository extends JpaRepository<TariffPlanEntity, UUID> {

    Optional<TariffPlanEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndCodeAndEffectiveFrom(UUID tenantId, String code, java.time.Instant effectiveFrom);

    Page<TariffPlanEntity> findByTenantIdOrderByEffectiveFromDesc(UUID tenantId, Pageable pageable);
}
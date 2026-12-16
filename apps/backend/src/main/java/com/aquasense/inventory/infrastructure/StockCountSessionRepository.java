package com.aquasense.inventory.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface StockCountSessionRepository extends JpaRepository<StockCountSessionEntity, UUID> {

    Optional<StockCountSessionEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Page<StockCountSessionEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
}
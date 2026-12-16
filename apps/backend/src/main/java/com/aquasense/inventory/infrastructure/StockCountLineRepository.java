package com.aquasense.inventory.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StockCountLineRepository extends JpaRepository<StockCountLineEntity, UUID> {

    List<StockCountLineEntity> findByTenantIdAndSessionIdOrderByCreatedAtAsc(UUID tenantId, UUID sessionId);

    Optional<StockCountLineEntity> findByTenantIdAndSessionIdAndInventoryItemId(
            UUID tenantId, UUID sessionId, UUID inventoryItemId);

    Optional<StockCountLineEntity> findByTenantIdAndSessionIdAndId(UUID tenantId, UUID sessionId, UUID lineId);
}
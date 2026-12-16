package com.aquasense.inventory.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StockMovementRepository extends JpaRepository<StockMovementEntity, UUID> {

    Optional<StockMovementEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query(
            """
            SELECT m FROM StockMovementEntity m
            WHERE m.tenantId = :tenantId
              AND (:inventoryItemId IS NULL OR m.inventoryItemId = :inventoryItemId)
              AND (:stockLocationId IS NULL OR m.stockLocationId = :stockLocationId)
              AND (:movementType IS NULL OR m.movementType = :movementType)
            """)
    Page<StockMovementEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("inventoryItemId") UUID inventoryItemId,
            @Param("stockLocationId") UUID stockLocationId,
            @Param("movementType") String movementType,
            Pageable pageable);
}
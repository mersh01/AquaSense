package com.aquasense.inventory.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface InventorySerialUnitRepository extends JpaRepository<InventorySerialUnitEntity, UUID> {

    Optional<InventorySerialUnitEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndSerialNumber(UUID tenantId, String serialNumber);

    @Query(
            """
            SELECT u FROM InventorySerialUnitEntity u
            WHERE u.tenantId = :tenantId
              AND (:inventoryItemId IS NULL OR u.inventoryItemId = :inventoryItemId)
              AND (:stockLocationId IS NULL OR u.stockLocationId = :stockLocationId)
              AND (:status IS NULL OR u.status = :status)
              AND (
                :q IS NULL OR :q = ''
                OR LOWER(u.serialNumber) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            """)
    Page<InventorySerialUnitEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("inventoryItemId") UUID inventoryItemId,
            @Param("stockLocationId") UUID stockLocationId,
            @Param("status") String status,
            Pageable pageable);
}
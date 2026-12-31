package com.aquasense.inventory.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StockBalanceRepository extends JpaRepository<StockBalanceEntity, StockBalanceEntity.StockBalanceId> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            """
            SELECT b FROM StockBalanceEntity b
            WHERE b.id.tenantId = :tenantId
              AND b.id.inventoryItemId = :inventoryItemId
              AND b.id.stockLocationId = :stockLocationId
            """)
    Optional<StockBalanceEntity> findForUpdate(
            @Param("tenantId") UUID tenantId,
            @Param("inventoryItemId") UUID inventoryItemId,
            @Param("stockLocationId") UUID stockLocationId);

    @Query(
            """
            SELECT b FROM StockBalanceEntity b
            WHERE b.id.tenantId = :tenantId
              AND (:inventoryItemId IS NULL OR b.id.inventoryItemId = :inventoryItemId)
              AND (:stockLocationId IS NULL OR b.id.stockLocationId = :stockLocationId)
            """)
    Page<StockBalanceEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("inventoryItemId") UUID inventoryItemId,
            @Param("stockLocationId") UUID stockLocationId,
            Pageable pageable);

    @Query(
            """
            SELECT b FROM StockBalanceEntity b
            JOIN InventoryItemEntity i ON i.id = b.id.inventoryItemId AND i.tenantId = b.id.tenantId
            WHERE b.id.tenantId = :tenantId
              AND i.minimumStock IS NOT NULL
              AND b.quantityOnHand < i.minimumStock
              AND i.status = 'ACTIVE'
            """)
    Page<StockBalanceEntity> findLowStock(@Param("tenantId") UUID tenantId, Pageable pageable);

    @Query(
            """
            SELECT b FROM StockBalanceEntity b
            JOIN StockLocationEntity l ON l.id = b.id.stockLocationId AND l.tenantId = b.id.tenantId
            WHERE b.id.tenantId = :tenantId
              AND l.locationType = 'CUSTODY'
              AND l.holderUserId = :holderUserId
              AND b.quantityOnHand > 0
            """)
    Page<StockBalanceEntity> findPositiveCustodyBalances(
            @Param("tenantId") UUID tenantId, @Param("holderUserId") UUID holderUserId, Pageable pageable);
}
package com.aquasense.inventory.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventorySerialUnitRepository extends JpaRepository<InventorySerialUnitEntity, UUID> {

    Optional<InventorySerialUnitEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<InventorySerialUnitEntity> findByTenantIdAndIdIn(UUID tenantId, java.util.Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from InventorySerialUnitEntity u where u.tenantId = :tenantId and u.id = :unitId")
    Optional<InventorySerialUnitEntity> findForUpdate(@Param("tenantId") UUID tenantId, @Param("unitId") UUID unitId);

    @Query("""
            select u.id as unitId, u.deviceId as deviceId, u.serialNumber as serialNumber
            from InventorySerialUnitEntity u
            join InventoryItemEntity i on i.tenantId = u.tenantId and i.id = u.inventoryItemId
            join StockLocationEntity l on l.tenantId = u.tenantId and l.id = u.stockLocationId
            join StockBalanceEntity b on b.id.tenantId = u.tenantId
                and b.id.inventoryItemId = i.id and b.id.stockLocationId = l.id
            where u.tenantId = :tenantId and l.organizationUnitId = :organizationUnitId
              and u.status = 'IN_STOCK' and u.deviceId is not null
              and i.status = 'ACTIVE' and i.tracksSerial = true and l.status = 'ACTIVE'
              and b.quantityOnHand >= 1
              and locate(lower(:query), lower(u.serialNumber)) > 0
            order by case when u.serialNumber = :query then 0 else 1 end, u.serialNumber
            """)
    List<FieldCandidate> fieldCandidates(
            @Param("tenantId") UUID tenantId,
            @Param("organizationUnitId") UUID organizationUnitId,
            @Param("query") String query,
            Pageable pageable);

    @Query("""
            select u.id as unitId, u.deviceId as deviceId, u.serialNumber as serialNumber
            from InventorySerialUnitEntity u
            join InventoryItemEntity i on i.tenantId = u.tenantId and i.id = u.inventoryItemId
            join StockLocationEntity l on l.tenantId = u.tenantId and l.id = u.stockLocationId
            join StockBalanceEntity b on b.id.tenantId = u.tenantId
                and b.id.inventoryItemId = i.id and b.id.stockLocationId = l.id
            where u.tenantId = :tenantId and l.locationType = 'CUSTODY'
              and l.holderUserId = :holderUserId and l.organizationUnitId = :organizationUnitId
              and u.status = 'IN_STOCK' and u.deviceId is not null
              and i.status = 'ACTIVE' and i.tracksSerial = true and l.status = 'ACTIVE'
              and b.quantityOnHand >= 1
              and locate(lower(:query), lower(u.serialNumber)) > 0
            order by case when u.serialNumber = :query then 0 else 1 end, u.serialNumber
            """)
    List<FieldCandidate> holderFieldCandidates(
            @Param("tenantId") UUID tenantId,
            @Param("holderUserId") UUID holderUserId,
            @Param("organizationUnitId") UUID organizationUnitId,
            @Param("query") String query,
            Pageable pageable);

    interface FieldCandidate {
        UUID getUnitId();
        UUID getDeviceId();
        String getSerialNumber();
    }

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
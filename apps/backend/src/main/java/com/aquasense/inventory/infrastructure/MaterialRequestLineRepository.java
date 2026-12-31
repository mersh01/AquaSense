package com.aquasense.inventory.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MaterialRequestLineRepository extends JpaRepository<MaterialRequestLineEntity, UUID> {

    List<MaterialRequestLineEntity> findByTenantIdAndMaterialRequestIdOrderByIdAsc(
            UUID tenantId, UUID materialRequestId);

    List<MaterialRequestLineEntity> findByTenantIdAndMaterialRequestIdInOrderByIdAsc(
            UUID tenantId, Collection<UUID> materialRequestIds);

    @Query(
            """
            SELECT l FROM MaterialRequestLineEntity l, MaterialRequestEntity r
            WHERE l.tenantId = :tenantId AND r.tenantId = l.tenantId AND r.id = l.materialRequestId
              AND l.inventoryItemId = :inventoryItemId
              AND COALESCE(l.currentHolderUserId, r.recipientUserId) = :holderUserId
              AND (l.receivedQuantity - l.returnedQuantity - l.usedQuantity - l.transferredQuantity) > 0
            ORDER BY r.submittedAt ASC, l.id ASC
            """)
    List<MaterialRequestLineEntity> findOpenHoldingLines(
            @Param("tenantId") UUID tenantId,
            @Param("holderUserId") UUID holderUserId,
            @Param("inventoryItemId") UUID inventoryItemId);

    @Query(
            """
            SELECT l FROM MaterialRequestLineEntity l, MaterialRequestEntity r
            WHERE l.tenantId = :tenantId AND r.tenantId = l.tenantId AND r.id = l.materialRequestId
              AND l.serialUnitId = :serialUnitId
              AND COALESCE(l.currentHolderUserId, r.recipientUserId) = :holderUserId
              AND (l.receivedQuantity - l.returnedQuantity - l.usedQuantity - l.transferredQuantity) > 0
            """)
    List<MaterialRequestLineEntity> findOpenSerialHoldingLines(
            @Param("tenantId") UUID tenantId,
            @Param("holderUserId") UUID holderUserId,
            @Param("serialUnitId") UUID serialUnitId);
}
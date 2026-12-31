package com.aquasense.inventory.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryItemRepository extends JpaRepository<InventoryItemEntity, UUID> {

    Optional<InventoryItemEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<InventoryItemEntity> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    boolean existsByTenantIdAndItemCode(UUID tenantId, String itemCode);

    @Query(
            """
            SELECT i FROM InventoryItemEntity i
            WHERE i.tenantId = :tenantId
            AND (:status IS NULL OR i.status = :status)
            AND (:category IS NULL OR i.category = :category)
            AND (
              :q IS NULL OR :q = ''
              OR LOWER(i.name) LIKE LOWER(CONCAT('%', :q, '%'))
              OR LOWER(i.itemCode) LIKE LOWER(CONCAT('%', :q, '%'))
            )
            """)
    Page<InventoryItemEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("status") String status,
            @Param("category") String category,
            Pageable pageable);
}
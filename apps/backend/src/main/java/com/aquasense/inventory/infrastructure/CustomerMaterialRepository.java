package com.aquasense.inventory.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CustomerMaterialRepository extends JpaRepository<CustomerMaterialEntity, UUID> {

    Optional<CustomerMaterialEntity> findByTenantIdAndStockMovementId(UUID tenantId, UUID stockMovementId);

    Optional<CustomerMaterialEntity> findByTenantIdAndFieldReviewId(UUID tenantId, UUID fieldReviewId);

    @Query(
            """
            SELECT c FROM CustomerMaterialEntity c
            WHERE c.tenantId = :tenantId
              AND (:serviceConnectionId IS NULL OR c.serviceConnectionId = :serviceConnectionId)
              AND (:customerId IS NULL OR c.customerId = :customerId)
            ORDER BY c.registeredAt DESC
            """)
    Page<CustomerMaterialEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("serviceConnectionId") UUID serviceConnectionId,
            @Param("customerId") UUID customerId,
            Pageable pageable);
}
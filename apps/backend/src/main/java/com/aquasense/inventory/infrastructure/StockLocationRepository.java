package com.aquasense.inventory.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StockLocationRepository extends JpaRepository<StockLocationEntity, UUID> {

    Optional<StockLocationEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    java.util.List<StockLocationEntity> findByTenantIdAndIdIn(UUID tenantId, java.util.Collection<UUID> ids);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);

    Optional<StockLocationEntity> findByTenantIdAndLocationTypeAndHolderUserId(
            UUID tenantId, String locationType, UUID holderUserId);

    @Query(
            """
            SELECT l FROM StockLocationEntity l
            WHERE l.tenantId = :tenantId
            AND (:status IS NULL OR l.status = :status)
            AND (:organizationUnitId IS NULL OR l.organizationUnitId = :organizationUnitId)
            AND (
              :q IS NULL OR :q = ''
              OR LOWER(l.name) LIKE LOWER(CONCAT('%', :q, '%'))
              OR LOWER(l.code) LIKE LOWER(CONCAT('%', :q, '%'))
            )
            """)
    Page<StockLocationEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("status") String status,
            @Param("organizationUnitId") UUID organizationUnitId,
            Pageable pageable);
}
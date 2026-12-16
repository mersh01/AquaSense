package com.aquasense.gis.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ServiceBoundaryRepository extends JpaRepository<ServiceBoundaryEntity, UUID> {

    Optional<ServiceBoundaryEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query(
            """
            SELECT b FROM ServiceBoundaryEntity b
            WHERE b.tenantId = :tenantId
              AND (:organizationUnitId IS NULL OR b.organizationUnitId = :organizationUnitId)
            """)
    Page<ServiceBoundaryEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("organizationUnitId") UUID organizationUnitId,
            Pageable pageable);
}
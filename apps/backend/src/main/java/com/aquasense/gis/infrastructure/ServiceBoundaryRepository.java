package com.aquasense.gis.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceBoundaryRepository extends JpaRepository<ServiceBoundaryEntity, UUID> {

    Optional<ServiceBoundaryEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<ServiceBoundaryEntity> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    @Query(
            """
            SELECT b FROM ServiceBoundaryEntity b
            WHERE b.tenantId = :tenantId
              AND (:organizationUnitId IS NULL OR b.organizationUnitId = :organizationUnitId)
              AND (
                :q IS NULL OR :q = ''
                OR LOWER(b.name) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            """)
    Page<ServiceBoundaryEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("organizationUnitId") UUID organizationUnitId,
            @Param("q") String q,
            Pageable pageable);

    @Query(
            """
            SELECT b FROM ServiceBoundaryEntity b
            WHERE b.tenantId = :tenantId
              AND b.organizationUnitId IN :organizationUnitIds
            """)
    List<ServiceBoundaryEntity> findByTenantIdAndOrganizationUnitIdIn(
            @Param("tenantId") UUID tenantId, @Param("organizationUnitIds") Collection<UUID> organizationUnitIds);
}
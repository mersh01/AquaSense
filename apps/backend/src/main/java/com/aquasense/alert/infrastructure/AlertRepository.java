package com.aquasense.alert.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AlertRepository extends JpaRepository<AlertEntity, UUID> {

    Optional<AlertEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query(
            """
            SELECT a FROM AlertEntity a
            WHERE a.tenantId = :tenantId
              AND a.dedupeKey = :dedupeKey
              AND a.status <> 'RESOLVED'
            """)
    Optional<AlertEntity> findActiveByTenantIdAndDedupeKey(
            @Param("tenantId") UUID tenantId, @Param("dedupeKey") String dedupeKey);

    @Query(
            """
            SELECT a FROM AlertEntity a
            WHERE a.tenantId = :tenantId
              AND (:status IS NULL OR :status = '' OR a.status = :status)
              AND (:severity IS NULL OR :severity = '' OR a.severity = :severity)
              AND (:organizationUnitId IS NULL OR a.organizationUnitId = :organizationUnitId)
            """)
    Page<AlertEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("severity") String severity,
            @Param("organizationUnitId") UUID organizationUnitId,
            Pageable pageable);
}

package com.aquasense.audit.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLogEntity, UUID> {

    List<AuditLogEntity> findByResourceTypeAndResourceIdOrderByCreatedAtDesc(
            String resourceType, UUID resourceId);

    Page<AuditLogEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    @Query(
            """
            SELECT DISTINCT a.action FROM AuditLogEntity a
            WHERE a.tenantId = :tenantId
            ORDER BY a.action
            """)
    List<String> distinctActions(@Param("tenantId") UUID tenantId);

    @Query(
            """
            SELECT DISTINCT a.resourceType FROM AuditLogEntity a
            WHERE a.tenantId = :tenantId
            ORDER BY a.resourceType
            """)
    List<String> distinctResourceTypes(@Param("tenantId") UUID tenantId);

    @Query(
            """
            SELECT a FROM AuditLogEntity a
            WHERE a.tenantId = :tenantId
              AND (:action IS NULL OR :action = '' OR a.action = :action)
              AND (:resourceType IS NULL OR :resourceType = '' OR a.resourceType = :resourceType)
              AND (CAST(:from AS timestamp) IS NULL OR a.createdAt >= :from)
              AND (CAST(:to AS timestamp) IS NULL OR a.createdAt <= :to)
            ORDER BY a.createdAt DESC
            """)
    Page<AuditLogEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("action") String action,
            @Param("resourceType") String resourceType,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);
}
package com.aquasense.maintenance.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PreventiveMaintenanceScheduleRepository
        extends JpaRepository<PreventiveMaintenanceScheduleEntity, UUID> {

    Optional<PreventiveMaintenanceScheduleEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<PreventiveMaintenanceScheduleEntity> findByTenantIdAndOpenWorkOrderId(
            UUID tenantId, UUID openWorkOrderId);

    Page<PreventiveMaintenanceScheduleEntity> findByTenantIdOrderByNextDueAtAsc(
            UUID tenantId, Pageable pageable);

    @Query(
            """
            SELECT s FROM PreventiveMaintenanceScheduleEntity s
            WHERE s.tenantId = :tenantId
              AND s.status = 'ACTIVE'
              AND s.nextDueAt <= :asOf
              AND (:organizationUnitId IS NULL OR s.organizationUnitId = :organizationUnitId)
            ORDER BY s.nextDueAt ASC
            """)
    List<PreventiveMaintenanceScheduleEntity> findDueOrOverdue(
            @Param("tenantId") UUID tenantId,
            @Param("asOf") Instant asOf,
            @Param("organizationUnitId") UUID organizationUnitId);

    @Query(
            """
            SELECT s FROM PreventiveMaintenanceScheduleEntity s
            WHERE s.tenantId = :tenantId
              AND s.status = 'ACTIVE'
              AND s.nextDueAt <= :asOf
              AND s.openWorkOrderId IS NULL
              AND (:organizationUnitId IS NULL OR s.organizationUnitId = :organizationUnitId)
            ORDER BY s.nextDueAt ASC
            """)
    List<PreventiveMaintenanceScheduleEntity> findActionableDueTasks(
            @Param("tenantId") UUID tenantId,
            @Param("asOf") Instant asOf,
            @Param("organizationUnitId") UUID organizationUnitId);
}
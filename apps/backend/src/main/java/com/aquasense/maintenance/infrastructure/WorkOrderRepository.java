package com.aquasense.maintenance.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkOrderRepository extends JpaRepository<WorkOrderEntity, UUID> {

    Optional<WorkOrderEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<WorkOrderEntity> findByTenantIdAndMaintenanceRequestIdOrderByCreatedAtDesc(
            UUID tenantId, UUID maintenanceRequestId);

    @Query(
            """
            SELECT w FROM WorkOrderEntity w
            WHERE w.tenantId = :tenantId
              AND (:status IS NULL OR w.status = :status)
              AND (:assignedTo IS NULL OR w.assignedTo = :assignedTo)
              AND (:organizationUnitId IS NULL OR w.organizationUnitId = :organizationUnitId)
            """)
    Page<WorkOrderEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("assignedTo") UUID assignedTo,
            @Param("organizationUnitId") UUID organizationUnitId,
            Pageable pageable);

    @Query(
            """
            SELECT COUNT(w) FROM WorkOrderEntity w
            WHERE w.tenantId = :tenantId
              AND w.assignedTo = :userId
              AND w.status NOT IN ('COMPLETED', 'CANCELLED')
            """)
    long countOpenAssignments(@Param("tenantId") UUID tenantId, @Param("userId") UUID userId);
}
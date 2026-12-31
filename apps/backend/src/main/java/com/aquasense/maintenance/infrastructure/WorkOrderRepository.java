package com.aquasense.maintenance.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkOrderRepository extends JpaRepository<WorkOrderEntity, UUID> {

    Optional<WorkOrderEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<WorkOrderEntity> findByTenantIdAndIdIn(UUID tenantId, java.util.Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<WorkOrderEntity> findLockedByTenantIdAndId(UUID tenantId, UUID id);

    Optional<WorkOrderEntity> findByTenantIdAndIdAndAssignedTo(UUID tenantId, UUID id, UUID assignedTo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<WorkOrderEntity> findLockedByTenantIdAndIdAndAssignedTo(UUID tenantId, UUID id, UUID assignedTo);

    // The hierarchy API checks existence, not activation. Restrict the assignment projection
    // to active operating units before applying the caller's time-bound permission scopes.
    @Query(value = """
            SELECT DISTINCT w.organization_unit_id
            FROM work_orders w JOIN organization_units u
              ON u.tenant_id = w.tenant_id AND u.id = w.organization_unit_id
            WHERE w.tenant_id = :tenantId AND w.assigned_to = :userId AND u.status = 'ACTIVE'
            """, nativeQuery = true)
    List<UUID> activeAssignedUnits(@Param("tenantId") UUID tenantId, @Param("userId") UUID userId);

    @Query(value = """
            SELECT w AS workOrder, r AS maintenanceRequest
            FROM WorkOrderEntity w JOIN MaintenanceRequestEntity r
              ON r.tenantId = w.tenantId AND r.id = w.maintenanceRequestId
            WHERE w.tenantId = :tenantId AND w.assignedTo = :userId AND w.organizationUnitId IN :units
              AND (:status IS NULL OR w.status = :status)
            ORDER BY w.updatedAt DESC, w.id ASC
            """, countQuery = """
            SELECT COUNT(w) FROM WorkOrderEntity w
            WHERE w.tenantId = :tenantId AND w.assignedTo = :userId AND w.organizationUnitId IN :units
              AND (:status IS NULL OR w.status = :status)
            """)
    Page<Assignment> assignedOrders(
            @Param("tenantId") UUID tenantId, @Param("userId") UUID userId, @Param("units") List<UUID> units,
            @Param("status") String status, Pageable pageable);

    @Query(value = """
            SELECT w AS workOrder, r AS maintenanceRequest
            FROM WorkOrderEntity w JOIN MaintenanceRequestEntity r
              ON r.tenantId = w.tenantId AND r.id = w.maintenanceRequestId
            WHERE w.tenantId = :tenantId AND w.assignedTo = :userId AND w.organizationUnitId IN :units
              AND (:status IS NULL OR w.status = :status)
              AND (
                :q IS NULL OR :q = ''
                OR LOWER(w.workOrderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(COALESCE(w.notes, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(w.status) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(r.issueType) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            ORDER BY w.updatedAt DESC, w.id ASC
            """, countQuery = """
            SELECT COUNT(w) FROM WorkOrderEntity w JOIN MaintenanceRequestEntity r
              ON r.tenantId = w.tenantId AND r.id = w.maintenanceRequestId
            WHERE w.tenantId = :tenantId AND w.assignedTo = :userId AND w.organizationUnitId IN :units
              AND (:status IS NULL OR w.status = :status)
              AND (
                :q IS NULL OR :q = ''
                OR LOWER(w.workOrderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(COALESCE(w.notes, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(w.status) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(r.issueType) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            """)
    Page<Assignment> assignedOrdersMatching(
            @Param("tenantId") UUID tenantId, @Param("userId") UUID userId, @Param("units") List<UUID> units,
            @Param("status") String status, @Param("q") String q, Pageable pageable);

    interface Assignment {
        WorkOrderEntity getWorkOrder();
        MaintenanceRequestEntity getMaintenanceRequest();
    }

    @Query("""
            SELECT w.status AS status, COUNT(w) AS total FROM WorkOrderEntity w
            WHERE w.tenantId = :tenantId AND w.assignedTo = :userId AND w.organizationUnitId IN :units
            GROUP BY w.status
            """)
    List<StatusCount> assignedCounts(
            @Param("tenantId") UUID tenantId, @Param("userId") UUID userId, @Param("units") List<UUID> units);

    interface StatusCount {
        String getStatus();
        long getTotal();
    }

    List<WorkOrderEntity> findByTenantIdAndMaintenanceRequestIdOrderByCreatedAtDesc(
            UUID tenantId, UUID maintenanceRequestId);

    @Query(
            """
            SELECT w FROM WorkOrderEntity w
            WHERE w.tenantId = :tenantId
              AND (:status IS NULL OR w.status = :status)
              AND (:assignedTo IS NULL OR w.assignedTo = :assignedTo)
              AND (:organizationUnitId IS NULL OR w.organizationUnitId = :organizationUnitId)
              AND (
                :q IS NULL OR :q = ''
                OR LOWER(w.workOrderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(COALESCE(w.notes, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(w.status) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            """)
    Page<WorkOrderEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("assignedTo") UUID assignedTo,
            @Param("organizationUnitId") UUID organizationUnitId,
            @Param("q") String q,
            Pageable pageable);

    @Query(
            """
            SELECT COUNT(w) FROM WorkOrderEntity w
            WHERE w.tenantId = :tenantId
              AND w.assignedTo = :userId
              AND w.status NOT IN ('COMPLETED', 'CANCELLED')
            """)
    long countOpenAssignments(@Param("tenantId") UUID tenantId, @Param("userId") UUID userId);

    @Query("""
            SELECT w FROM WorkOrderEntity w
            WHERE w.tenantId = :tenantId
              AND w.assignedTo = :userId
              AND w.status NOT IN ('COMPLETED', 'CANCELLED')
              AND (:organizationUnitId IS NULL OR w.organizationUnitId = :organizationUnitId)
            ORDER BY w.createdAt DESC, w.id ASC
            """)
    List<WorkOrderEntity> findOpenAssigned(
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId,
            @Param("organizationUnitId") UUID organizationUnitId);
}
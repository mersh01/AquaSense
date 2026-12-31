package com.aquasense.maintenance.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MaintenanceRequestRepository extends JpaRepository<MaintenanceRequestEntity, UUID> {

    Optional<MaintenanceRequestEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<MaintenanceRequestEntity> findByTenantIdAndIdIn(UUID tenantId, Collection<UUID> ids);

    Page<MaintenanceRequestEntity> findByTenantIdAndServiceConnectionIdInOrderByCreatedAtDesc(
            UUID tenantId, Collection<UUID> serviceConnectionIds, Pageable pageable);

    Optional<MaintenanceRequestEntity> findByTenantIdAndIdAndServiceConnectionIdIn(
            UUID tenantId, UUID id, Collection<UUID> serviceConnectionIds);

    @Query(
            """
            SELECT r FROM MaintenanceRequestEntity r
            WHERE r.tenantId = :tenantId
              AND (:status IS NULL OR r.status = :status)
              AND (:serviceConnectionId IS NULL OR r.serviceConnectionId = :serviceConnectionId)
              AND (:deviceId IS NULL OR r.deviceId = :deviceId)
            """)
    Page<MaintenanceRequestEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("serviceConnectionId") UUID serviceConnectionId,
            @Param("deviceId") UUID deviceId,
            Pageable pageable);
}
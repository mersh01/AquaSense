package com.aquasense.device.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<DeviceEntity, UUID> {

    Page<DeviceEntity> findByTenantId(UUID tenantId, Pageable pageable);

    @Query(
            """
            SELECT d FROM DeviceEntity d
            WHERE d.tenantId = :tenantId
            AND (
              :q IS NULL OR :q = ''
              OR LOWER(d.serialNumber) LIKE LOWER(CONCAT('%', :q, '%'))
              OR LOWER(d.externalDeviceId) LIKE LOWER(CONCAT('%', :q, '%'))
              OR LOWER(d.status) LIKE LOWER(CONCAT('%', :q, '%'))
            )
            """)
    Page<DeviceEntity> search(
            @Param("tenantId") UUID tenantId, @Param("q") String q, Pageable pageable);

    Optional<DeviceEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DeviceEntity d where d.tenantId = :tenantId and d.id = :deviceId")
    Optional<DeviceEntity> findForUpdate(@Param("tenantId") UUID tenantId, @Param("deviceId") UUID deviceId);

    @Query("""
            select d.id as id, d.serialNumber as serialNumber, m.modelName as model
            from DeviceEntity d join DeviceModelEntity m on m.id = d.deviceModelId
            where d.tenantId = :tenantId and d.id in :deviceIds
              and d.status in ('REGISTERED', 'PROVISIONED')
              and not exists (
                select i.id from DeviceInstallationEntity i
                where i.tenantId = d.tenantId and i.deviceId = d.id and i.installationStatus = 'ACTIVE'
              )
            """)
    List<AvailableMeterRow> findAvailableMeters(
            @Param("tenantId") UUID tenantId, @Param("deviceIds") Set<UUID> deviceIds);

    interface AvailableMeterRow {
        UUID getId();
        String getSerialNumber();
        String getModel();
    }

    boolean existsByTenantIdAndSerialNumber(UUID tenantId, String serialNumber);

    boolean existsByTenantIdAndExternalDeviceId(UUID tenantId, String externalDeviceId);

    java.util.Optional<DeviceEntity> findByTenantIdAndExternalDeviceId(UUID tenantId, String externalDeviceId);
}
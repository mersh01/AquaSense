package com.aquasense.device.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceInstallationRepository extends JpaRepository<DeviceInstallationEntity, UUID> {

    List<DeviceInstallationEntity> findByTenantIdAndDeviceIdOrderByInstalledAtDesc(UUID tenantId, UUID deviceId);

    List<DeviceInstallationEntity> findByTenantIdAndServiceConnectionIdOrderByInstalledAtDesc(
            UUID tenantId, UUID serviceConnectionId);

    Optional<DeviceInstallationEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndDeviceIdAndInstallationStatus(UUID tenantId, UUID deviceId, String status);

    boolean existsByTenantIdAndServiceConnectionIdAndInstallationStatus(
            UUID tenantId, UUID serviceConnectionId, String status);
}
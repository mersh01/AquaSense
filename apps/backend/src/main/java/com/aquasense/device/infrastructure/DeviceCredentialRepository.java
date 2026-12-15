package com.aquasense.device.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceCredentialRepository extends JpaRepository<DeviceCredentialEntity, UUID> {

    List<DeviceCredentialEntity> findByTenantIdAndDeviceIdOrderByCreatedAtDesc(UUID tenantId, UUID deviceId);

    List<DeviceCredentialEntity> findByTenantIdAndDeviceIdAndRevokedAtIsNullOrderByCreatedAtDesc(
            UUID tenantId, UUID deviceId);

    Optional<DeviceCredentialEntity> findByTenantIdAndIdAndDeviceId(UUID tenantId, UUID id, UUID deviceId);
}
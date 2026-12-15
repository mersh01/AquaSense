package com.aquasense.device.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DeviceCredentialRepository extends JpaRepository<DeviceCredentialEntity, UUID> {

    List<DeviceCredentialEntity> findByTenantIdAndDeviceIdAndRevokedAtIsNullOrderByCreatedAtDesc(
            UUID tenantId, UUID deviceId);
}
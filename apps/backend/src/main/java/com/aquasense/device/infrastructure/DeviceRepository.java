package com.aquasense.device.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<DeviceEntity, UUID> {

    Page<DeviceEntity> findByTenantId(UUID tenantId, Pageable pageable);

    Optional<DeviceEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndSerialNumber(UUID tenantId, String serialNumber);

    boolean existsByTenantIdAndExternalDeviceId(UUID tenantId, String externalDeviceId);

    java.util.Optional<DeviceEntity> findByTenantIdAndExternalDeviceId(UUID tenantId, String externalDeviceId);
}
package com.aquasense.device.api;

import java.util.Optional;
import java.util.UUID;

public interface DeviceQueryApi {

    Optional<DeviceRef> findByExternalDeviceId(UUID tenantId, String externalDeviceId);

    Optional<DeviceRef> findById(UUID tenantId, UUID deviceId);

    record DeviceRef(UUID id, String externalDeviceId, String status) {}
}
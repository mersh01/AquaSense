package com.aquasense.device.api;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface DeviceQueryApi {

    Optional<DeviceRef> findByExternalDeviceId(UUID tenantId, String externalDeviceId);

    Optional<DeviceRef> findById(UUID tenantId, UUID deviceId);

    Optional<DeviceRef> findActiveDeviceForServiceConnection(UUID tenantId, UUID serviceConnectionId);

    /**
     * Resolves the device with an ACTIVE installation on the given connection within the tenant.
     */
    DeviceRef requireActiveDeviceForServiceConnection(UUID tenantId, UUID serviceConnectionId);

    Optional<DeviceSerialRef> findSerialByDeviceId(UUID tenantId, UUID deviceId);

    /** Batch eligibility lookup for a page of linked stock in the current tenant. */
    Map<UUID, AvailableMeter> findAvailableMeters(Set<UUID> deviceIds);

    record AvailableMeter(String serialNumber, String model) {}

    record DeviceRef(UUID id, String externalDeviceId, String status, Instant lastSeenAt) {}

    record DeviceSerialRef(UUID id, String serialNumber, String status) {}
}
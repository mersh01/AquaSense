package com.aquasense.device.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface DeviceTelemetryApi {

    Optional<UUID> findActiveInstallationId(UUID tenantId, UUID deviceId);

    void recordSuccessfulCommunication(UUID tenantId, UUID deviceId, Instant communicatedAt);
}
package com.aquasense.device.api;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/** Cross-module access to meter install coordinates for map sync (FR-GIS-002). */
public interface DeviceInstallLocationApi {

    Optional<DeviceMapSyncContext> findMapSyncContext(UUID tenantId, UUID deviceId);

    void updateInstallLocation(
            UUID deviceId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters);

    record DeviceMapSyncContext(
            UUID deviceId,
            String serialNumber,
            UUID organizationUnitId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {}
}
package com.aquasense.device.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

public interface CustomerMeterInstallationApi {

    Map<UUID, Meter> activeByConnection(Collection<UUID> connectionIds);

    record Meter(
            UUID serviceConnectionId,
            UUID installationId,
            UUID deviceId,
            String serialNumber,
            String externalDeviceId,
            String manufacturer,
            String modelName,
            String status,
            String installationStatus,
            Instant installedAt,
            BigDecimal installLatitude,
            BigDecimal installLongitude) {}
}

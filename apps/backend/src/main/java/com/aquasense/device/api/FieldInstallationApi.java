package com.aquasense.device.api;

import java.math.BigDecimal;
import java.util.UUID;

public interface FieldInstallationApi {

    /** Returns null when the authorized connection has no active installation. */
    UUID activeDevice(UUID serviceConnectionId);

    void validateAvailable(UUID deviceId, String serialNumber);

    /** Called only by the authorized approval flow after customer acceptance. */
    void install(
            UUID serviceConnectionId,
            UUID deviceId,
            String serialNumber,
            UUID expectedOldDeviceId,
            String notes,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal accuracyMeters);
}

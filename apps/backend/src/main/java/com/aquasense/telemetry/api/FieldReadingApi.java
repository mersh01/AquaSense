package com.aquasense.telemetry.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface FieldReadingApi {

    /** Submits a manual reading in m3 and returns the actual submission approval status. */
    String submit(
            UUID deviceId,
            BigDecimal reading,
            Instant measuredAt,
            String photoUri,
            String notes,
            BigDecimal latitude,
            BigDecimal longitude);
}

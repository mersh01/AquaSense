package com.aquasense.telemetry.application;

import com.aquasense.telemetry.api.FieldReadingApi;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
public class FieldReadingService implements FieldReadingApi {

    private final ManualMeterReadingService manualReadings;

    public FieldReadingService(ManualMeterReadingService manualReadings) {
        this.manualReadings = manualReadings;
    }

    @Override
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.manual.submit')")
    @Transactional
    public String submit(
            UUID deviceId,
            BigDecimal reading,
            Instant measuredAt,
            String photoUri,
            String notes,
            BigDecimal latitude,
            BigDecimal longitude) {
        if (photoUri == null || !photoUri.startsWith("aquasense-file://")) {
            throw new InvalidTelemetryException("MISSING_EVIDENCE", "An uploaded field photo is required");
        }
        if (latitude == null || longitude == null || latitude.abs().compareTo(BigDecimal.valueOf(90)) > 0
                || longitude.abs().compareTo(BigDecimal.valueOf(180)) > 0) {
            throw new InvalidTelemetryException("INVALID_COORDINATES", "Valid field coordinates are required");
        }
        String evidence = "GPS: " + latitude + ", " + longitude;
        if (notes != null && !notes.isBlank()) {
            evidence += "\n" + notes.strip();
        }
        return manualReadings.submit(deviceId, reading, "m3", measuredAt, photoUri, evidence, true).approvalStatus();
    }
}

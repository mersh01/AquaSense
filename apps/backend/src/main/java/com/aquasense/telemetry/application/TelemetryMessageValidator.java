package com.aquasense.telemetry.application;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

@Component
public class TelemetryMessageValidator {

    private static final Set<String> ALLOWED_UNITS = Set.of("m3", "L", "gal");
    private static final Duration MAX_FUTURE_SKEW = Duration.ofMinutes(15);

    public void validate(
            BigDecimal readingValue, String readingUnit, Instant measuredAt, Long sequenceNumber) {
        validateSequence(sequenceNumber);
        if (readingValue == null) {
            throw new InvalidTelemetryException("READING_VALUE_REQUIRED", "readingValue is required");
        }
        if (readingValue.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidTelemetryException("NEGATIVE_READING", "readingValue must not be negative");
        }
        if (readingUnit == null || readingUnit.isBlank()) {
            throw new InvalidTelemetryException("UNIT_REQUIRED", "readingUnit is required");
        }
        if (!ALLOWED_UNITS.contains(readingUnit)) {
            throw new InvalidTelemetryException("UNSUPPORTED_UNIT", "Unsupported readingUnit: " + readingUnit);
        }
        if (measuredAt == null) {
            throw new InvalidTelemetryException("MEASURED_AT_REQUIRED", "measuredAt is required");
        }
        if (measuredAt.isAfter(Instant.now().plus(MAX_FUTURE_SKEW))) {
            throw new InvalidTelemetryException("FUTURE_MEASURED_AT", "measuredAt is too far in the future");
        }
    }

    private void validateSequence(Long sequenceNumber) {
        if (sequenceNumber != null && sequenceNumber < 0) {
            throw new InvalidTelemetryException("NEGATIVE_SEQUENCE", "sequenceNumber must not be negative");
        }
    }
}
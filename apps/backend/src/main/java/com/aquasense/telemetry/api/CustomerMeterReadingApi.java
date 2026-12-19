package com.aquasense.telemetry.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CustomerMeterReadingApi {

    Optional<Reading> latest(UUID deviceId, UUID installationId, Instant from, Instant to);

    record Reading(Instant measuredAt, BigDecimal readingValue, String readingUnit) {}
}

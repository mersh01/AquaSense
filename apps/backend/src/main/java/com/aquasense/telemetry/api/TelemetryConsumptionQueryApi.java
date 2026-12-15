package com.aquasense.telemetry.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface TelemetryConsumptionQueryApi {

    BillableConsumptionSnapshot billableTotalsForDevice(UUID deviceId, Instant measuredFrom, Instant measuredTo);

    record BillableConsumptionSnapshot(
            UUID deviceId,
            Instant measuredFrom,
            Instant measuredTo,
            String unit,
            BigDecimal billableConsumption,
            BigDecimal excludedAnomalyVolume,
            long billableIntervalCount,
            long anomalyIntervalCount) {}
}
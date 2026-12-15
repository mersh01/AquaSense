package com.aquasense.telemetry.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class TelemetryConsumptionTotalService {

    private final TelemetryConsumptionIntervalService intervalService;

    public TelemetryConsumptionTotalService(TelemetryConsumptionIntervalService intervalService) {
        this.intervalService = intervalService;
    }

    @Transactional(readOnly = true)
    public ConsumptionTotal totalsForDevice(UUID deviceId, Instant measuredFrom, Instant measuredTo) {
        List<TelemetryConsumptionIntervalService.ConsumptionInterval> intervals =
                intervalService.intervalsForDevice(deviceId, measuredFrom, measuredTo);

        BigDecimal billable = BigDecimal.ZERO;
        BigDecimal excluded = BigDecimal.ZERO;
        long validCount = 0;
        long anomalyCount = 0;
        String unit = null;

        for (var interval : intervals) {
            unit = interval.unit();
            if (interval.billable()) {
                billable = billable.add(interval.consumption());
                validCount++;
            } else {
                excluded = excluded.add(interval.consumption().abs());
                anomalyCount++;
            }
        }

        return new ConsumptionTotal(
                deviceId,
                measuredFrom,
                measuredTo,
                unit,
                billable,
                excluded,
                validCount,
                anomalyCount,
                intervals.size());
    }

    public record ConsumptionTotal(
            UUID deviceId,
            Instant measuredFrom,
            Instant measuredTo,
            String unit,
            BigDecimal billableConsumption,
            BigDecimal excludedAnomalyVolume,
            long billableIntervalCount,
            long anomalyIntervalCount,
            long totalIntervalCount) {}
}
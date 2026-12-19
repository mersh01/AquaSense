package com.aquasense.telemetry.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
public class TelemetryConsumptionTotalService {

    private final TelemetryConsumptionIntervalService intervalService;

    public TelemetryConsumptionTotalService(TelemetryConsumptionIntervalService intervalService) {
        this.intervalService = intervalService;
    }

    @Transactional(readOnly = true)
    public ConsumptionTotal totalsForDevice(UUID deviceId, Instant measuredFrom, Instant measuredTo) {
        var totals = new Accumulator();
        intervalService.forEachInterval(deviceId, measuredFrom, measuredTo, totals::add);
        return new ConsumptionTotal(
                deviceId, measuredFrom, measuredTo, totals.unit, totals.billable, totals.excluded,
                totals.validCount, totals.anomalyCount, totals.validCount + totals.anomalyCount);
    }

    private static final class Accumulator {
        BigDecimal billable = BigDecimal.ZERO;
        BigDecimal excluded = BigDecimal.ZERO;
        long validCount = 0;
        long anomalyCount = 0;
        String unit = null;

        void add(TelemetryConsumptionIntervalService.ConsumptionInterval interval) {
            unit = interval.unit();
            if (interval.billable()) {
                billable = billable.add(interval.consumption());
                validCount++;
            } else {
                excluded = excluded.add(interval.consumption().abs());
                anomalyCount++;
            }
        }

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
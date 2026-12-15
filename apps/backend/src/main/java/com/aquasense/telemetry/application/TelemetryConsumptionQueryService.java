package com.aquasense.telemetry.application;

import com.aquasense.telemetry.api.TelemetryConsumptionQueryApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class TelemetryConsumptionQueryService implements TelemetryConsumptionQueryApi {

    private final TelemetryConsumptionTotalService consumptionTotalService;

    public TelemetryConsumptionQueryService(TelemetryConsumptionTotalService consumptionTotalService) {
        this.consumptionTotalService = consumptionTotalService;
    }

    @Override
    @Transactional(readOnly = true)
    public BillableConsumptionSnapshot billableTotalsForDevice(
            UUID deviceId, Instant measuredFrom, Instant measuredTo) {
        TelemetryConsumptionTotalService.ConsumptionTotal total =
                consumptionTotalService.totalsForDevice(deviceId, measuredFrom, measuredTo);
        return new BillableConsumptionSnapshot(
                total.deviceId(),
                total.measuredFrom(),
                total.measuredTo(),
                total.unit(),
                total.billableConsumption(),
                total.excludedAnomalyVolume(),
                total.billableIntervalCount(),
                total.anomalyIntervalCount());
    }
}
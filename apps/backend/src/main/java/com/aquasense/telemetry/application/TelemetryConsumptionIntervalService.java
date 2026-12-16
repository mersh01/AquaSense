package com.aquasense.telemetry.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.telemetry.infrastructure.MeterReadingEntity;
import com.aquasense.telemetry.infrastructure.MeterReadingRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Cumulative register deltas between consecutive readings (same device, ordered by {@code measuredAt}). */
@Service
public class TelemetryConsumptionIntervalService {

    private static final int MAX_INTERVALS = 500;

    private final MeterReadingRepository meterReadingRepository;
    private final DeviceQueryApi deviceQueryApi;

    public TelemetryConsumptionIntervalService(
            MeterReadingRepository meterReadingRepository, DeviceQueryApi deviceQueryApi) {
        this.meterReadingRepository = meterReadingRepository;
        this.deviceQueryApi = deviceQueryApi;
    }

    @Transactional(readOnly = true)
    public List<ConsumptionInterval> intervalsForDevice(
            UUID deviceId, Instant measuredFrom, Instant measuredTo) {
        if (measuredFrom == null || measuredTo == null) {
            throw new IllegalArgumentException("measuredFrom and measuredTo are required");
        }
        if (measuredFrom.isAfter(measuredTo)) {
            throw new IllegalArgumentException("measuredFrom must not be after measuredTo");
        }
        UUID tenantId = TenantContext.requireTenantId();
        deviceQueryApi
                .findById(tenantId, deviceId)
                .orElseThrow(() -> new UnknownDeviceException(deviceId.toString()));

        var page = meterReadingRepository
                .findByTenantIdAndDeviceIdAndValidationStatusInAndMeasuredAtBetweenOrderByMeasuredAtAsc(
                        tenantId,
                        deviceId,
                        List.of("ACCEPTED", "VALIDATED", "CORRECTED"),
                        measuredFrom,
                        measuredTo,
                        PageRequest.of(0, MAX_INTERVALS));

        List<MeterReadingEntity> readings = page.getContent();
        List<ConsumptionInterval> intervals = new ArrayList<>();
        for (int i = 1; i < readings.size(); i++) {
            MeterReadingEntity previous = readings.get(i - 1);
            MeterReadingEntity current = readings.get(i);
            if (!previous.getReadingUnit().equals(current.getReadingUnit())) {
                continue;
            }
            BigDecimal delta = current.getReadingValue().subtract(previous.getReadingValue());
            ConsumptionIntervalClassification classification = ConsumptionIntervalClassification.classify(delta);
            intervals.add(new ConsumptionInterval(
                    previous.getMeasuredAt(),
                    current.getMeasuredAt(),
                    previous.getReadingValue(),
                    current.getReadingValue(),
                    delta,
                    current.getReadingUnit(),
                    classification,
                    classification.billable()));
        }
        return intervals;
    }

    public record ConsumptionInterval(
            Instant periodStart,
            Instant periodEnd,
            BigDecimal startRegisterReading,
            BigDecimal endRegisterReading,
            BigDecimal consumption,
            String unit,
            ConsumptionIntervalClassification classification,
            boolean billable) {}
}
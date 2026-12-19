package com.aquasense.telemetry.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.telemetry.infrastructure.MeterReadingRepository;
import com.aquasense.telemetry.infrastructure.MeterReadingRepository.RegisterReading;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Cumulative register deltas between consecutive readings (same device, ordered by {@code measuredAt}). */
@Service
public class TelemetryConsumptionIntervalService {

    private static final int MAX_DETAIL_READINGS = 500;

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
        List<ConsumptionInterval> intervals = new ArrayList<>();
        visitIntervals(deviceId, measuredFrom, measuredTo, PageRequest.of(0, MAX_DETAIL_READINGS), intervals::add);
        return intervals;
    }

    void forEachInterval(UUID deviceId, Instant measuredFrom, Instant measuredTo, Consumer<ConsumptionInterval> consumer) {
        visitIntervals(deviceId, measuredFrom, measuredTo, Pageable.unpaged(), consumer);
    }

    private void visitIntervals(UUID deviceId, Instant measuredFrom, Instant measuredTo,
                                Pageable page, Consumer<ConsumptionInterval> consumer) {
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

        try (var readings = meterReadingRepository.streamConsumptionReadings(
                tenantId, deviceId, measuredFrom, measuredTo, page)) {
            var iterator = readings.iterator();
            if (!iterator.hasNext()) return;
            RegisterReading previous = iterator.next();
            while (iterator.hasNext()) {
                RegisterReading current = iterator.next();
                if (previous.getReadingUnit().equals(current.getReadingUnit())) {
                    consumer.accept(interval(previous, current));
                }
                previous = current;
            }
        }
    }

    private static ConsumptionInterval interval(RegisterReading previous, RegisterReading current) {
        BigDecimal delta = current.getReadingValue().subtract(previous.getReadingValue());
        ConsumptionIntervalClassification classification = ConsumptionIntervalClassification.classify(delta);
        return new ConsumptionInterval(
                previous.getMeasuredAt(), current.getMeasuredAt(),
                previous.getReadingValue(), current.getReadingValue(),
                delta, current.getReadingUnit(), classification, classification.billable());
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
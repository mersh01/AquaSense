package com.aquasense.telemetry.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.telemetry.infrastructure.MeterReadingEntity;
import com.aquasense.telemetry.infrastructure.MeterReadingRepository;
import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class TelemetryIngestionSummaryService {

    static final Duration FAILURE_WINDOW = Duration.ofHours(24);

    private final MeterReadingRepository meterReadingRepository;
    private final TelemetryIngestionFailureRepository failureRepository;
    private final DeviceQueryApi deviceQueryApi;

    public TelemetryIngestionSummaryService(
            MeterReadingRepository meterReadingRepository,
            TelemetryIngestionFailureRepository failureRepository,
            DeviceQueryApi deviceQueryApi) {
        this.meterReadingRepository = meterReadingRepository;
        this.failureRepository = failureRepository;
        this.deviceQueryApi = deviceQueryApi;
    }

    @Transactional(readOnly = true)
    public TelemetryIngestionSummary summarizeForDevice(UUID deviceId) {
        UUID tenantId = TenantContext.requireTenantId();
        deviceQueryApi
                .findById(tenantId, deviceId)
                .orElseThrow(() -> new UnknownDeviceException(deviceId.toString()));

        long acceptedReadingCount = meterReadingRepository.countByTenantIdAndDeviceId(tenantId, deviceId);
        Instant failuresSince = Instant.now().minus(FAILURE_WINDOW);
        long failureCountLast24Hours =
                failureRepository.countByTenantIdAndDeviceIdAndReceivedAtAfter(tenantId, deviceId, failuresSince);
        long totalFailureCount = failureRepository.countByTenantIdAndDeviceId(tenantId, deviceId);

        var latestReceived =
                meterReadingRepository.findFirstByTenantIdAndDeviceIdOrderByReceivedAtDesc(tenantId, deviceId);
        var latestFailure =
                failureRepository.findFirstByTenantIdAndDeviceIdOrderByReceivedAtDesc(tenantId, deviceId);

        Instant lastReadingReceivedAt = latestReceived.map(MeterReadingEntity::getReceivedAt).orElse(null);
        Instant lastMeasuredAt = latestReceived.map(MeterReadingEntity::getMeasuredAt).orElse(null);
        Long latestIngestLagSeconds = latestReceived
                .map(reading -> Duration.between(reading.getMeasuredAt(), reading.getReceivedAt()).getSeconds())
                .orElse(null);
        Instant lastFailureAt =
                latestFailure.map(f -> f.getReceivedAt()).orElse(null);

        return new TelemetryIngestionSummary(
                deviceId,
                acceptedReadingCount,
                failureCountLast24Hours,
                totalFailureCount,
                lastReadingReceivedAt,
                lastMeasuredAt,
                latestIngestLagSeconds,
                lastFailureAt);
    }

    public record TelemetryIngestionSummary(
            UUID deviceId,
            long acceptedReadingCount,
            long failureCountLast24Hours,
            long totalFailureCount,
            Instant lastReadingReceivedAt,
            Instant lastMeasuredAt,
            Long latestIngestLagSeconds,
            Instant lastFailureAt) {}
}
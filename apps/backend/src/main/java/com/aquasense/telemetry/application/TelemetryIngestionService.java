package com.aquasense.telemetry.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.device.api.DeviceTelemetryApi;
import com.aquasense.telemetry.infrastructure.MeterReadingEntity;
import com.aquasense.telemetry.infrastructure.MeterReadingRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
public class TelemetryIngestionService {

    public static final String STATUS_ACCEPTED = "ACCEPTED";

    private final DeviceQueryApi deviceQueryApi;
    private final DeviceTelemetryApi deviceTelemetryApi;
    private final MeterReadingRepository meterReadingRepository;

    public TelemetryIngestionService(
            DeviceQueryApi deviceQueryApi,
            DeviceTelemetryApi deviceTelemetryApi,
            MeterReadingRepository meterReadingRepository) {
        this.deviceQueryApi = deviceQueryApi;
        this.deviceTelemetryApi = deviceTelemetryApi;
        this.meterReadingRepository = meterReadingRepository;
    }

    @Transactional
    public MeterReadingEntity ingest(
            String externalDeviceId,
            String messageId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            Long sequenceNumber) {
        UUID tenantId = TenantContext.requireTenantId();

        var deviceRef = deviceQueryApi
                .findByExternalDeviceId(tenantId, externalDeviceId)
                .orElseThrow(() -> new UnknownDeviceException(externalDeviceId));

        var existing = meterReadingRepository.findByTenantIdAndDeviceIdAndMessageId(
                tenantId, deviceRef.id(), messageId);
        if (existing.isPresent()) {
            return existing.get();
        }

        UUID installationId =
                deviceTelemetryApi.findActiveInstallationId(tenantId, deviceRef.id()).orElse(null);

        MeterReadingEntity reading = new MeterReadingEntity();
        reading.setTenantId(tenantId);
        reading.setDeviceId(deviceRef.id());
        reading.setInstallationId(installationId);
        reading.setMessageId(messageId);
        reading.setSequenceNumber(sequenceNumber);
        reading.setReadingValue(readingValue);
        reading.setReadingUnit(readingUnit);
        reading.setMeasuredAt(measuredAt);
        reading.setValidationStatus(STATUS_ACCEPTED);
        MeterReadingEntity saved = meterReadingRepository.save(reading);

        deviceTelemetryApi.recordSuccessfulCommunication(tenantId, deviceRef.id(), Instant.now());
        return saved;
    }
}
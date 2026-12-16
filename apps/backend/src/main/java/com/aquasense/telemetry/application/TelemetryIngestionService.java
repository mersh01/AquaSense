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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class TelemetryIngestionService {

    public static final String STATUS_ACCEPTED = "ACCEPTED";

    private final DeviceQueryApi deviceQueryApi;
    private final DeviceTelemetryApi deviceTelemetryApi;
    private final MeterReadingRepository meterReadingRepository;
    private final TelemetryMessageValidator messageValidator;
    private final TelemetryIngestionFailureRecorder failureRecorder;
    private final TelemetryRawPayloadSupport rawPayloadSupport;

    public TelemetryIngestionService(
            DeviceQueryApi deviceQueryApi,
            DeviceTelemetryApi deviceTelemetryApi,
            MeterReadingRepository meterReadingRepository,
            TelemetryMessageValidator messageValidator,
            TelemetryIngestionFailureRecorder failureRecorder,
            TelemetryRawPayloadSupport rawPayloadSupport) {
        this.deviceQueryApi = deviceQueryApi;
        this.deviceTelemetryApi = deviceTelemetryApi;
        this.meterReadingRepository = meterReadingRepository;
        this.messageValidator = messageValidator;
        this.failureRecorder = failureRecorder;
        this.rawPayloadSupport = rawPayloadSupport;
    }

    @Transactional
    public IngestReadingResult ingest(
            String externalDeviceId,
            String messageId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            Long sequenceNumber) {
        return ingest(
                externalDeviceId,
                messageId,
                readingValue,
                readingUnit,
                measuredAt,
                sequenceNumber,
                TelemetryIngestionChannels.HTTP_API,
                null);
    }

    @Transactional
    public IngestReadingResult ingest(
            String externalDeviceId,
            String messageId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            Long sequenceNumber,
            String ingestionChannel,
            String rawPayloadJson) {
        UUID tenantId = TenantContext.requireTenantId();

        var deviceRef = deviceQueryApi
                .findByExternalDeviceId(tenantId, externalDeviceId)
                .orElseThrow(() -> new UnknownDeviceException(externalDeviceId));

        Map<String, Object> quarantinePayload =
                buildQuarantinePayload(
                        externalDeviceId,
                        messageId,
                        readingValue,
                        readingUnit,
                        measuredAt,
                        sequenceNumber,
                        ingestionChannel,
                        rawPayloadJson);

        try {
            messageValidator.validate(readingValue, readingUnit, measuredAt, sequenceNumber);
        } catch (InvalidTelemetryException ex) {
            failureRecorder.record(
                    deviceRef.id(),
                    externalDeviceId,
                    messageId,
                    ex.failureCode(),
                    ex.failureDetail(),
                    quarantinePayload);
            throw ex;
        }

        var existing = meterReadingRepository.findByTenantIdAndDeviceIdAndMessageId(
                tenantId, deviceRef.id(), messageId);
        if (existing.isPresent()) {
            return new IngestReadingResult(existing.get(), true);
        }

        if (sequenceNumber != null) {
            try {
                ensureMonotonicSequence(tenantId, deviceRef.id(), sequenceNumber);
            } catch (InvalidTelemetryException ex) {
                failureRecorder.record(
                        deviceRef.id(),
                        externalDeviceId,
                        messageId,
                        ex.failureCode(),
                        ex.failureDetail(),
                        quarantinePayload);
                throw ex;
            }
        }

        var payloadCapture = rawPayloadSupport.captureFromJsonString(rawPayloadJson);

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
        reading.setIngestionChannel(ingestionChannel);
        reading.setRawPayload(payloadCapture.json());
        reading.setPayloadSha256(payloadCapture.sha256());
        MeterReadingEntity saved = meterReadingRepository.save(reading);

        deviceTelemetryApi.recordSuccessfulCommunication(tenantId, deviceRef.id(), Instant.now());
        return new IngestReadingResult(saved, false);
    }

    private static Map<String, Object> buildQuarantinePayload(
            String externalDeviceId,
            String messageId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            Long sequenceNumber,
            String ingestionChannel,
            String rawPayloadJson) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("externalDeviceId", externalDeviceId);
        payload.put("messageId", messageId);
        payload.put("readingValue", readingValue);
        payload.put("readingUnit", readingUnit);
        payload.put("measuredAt", measuredAt != null ? measuredAt.toString() : null);
        payload.put("sequenceNumber", sequenceNumber);
        payload.put("ingestionChannel", ingestionChannel);
        if (rawPayloadJson != null && !rawPayloadJson.isBlank()) {
            payload.put("rawPayload", rawPayloadJson);
        }
        return payload;
    }

    private void ensureMonotonicSequence(UUID tenantId, UUID deviceId, long sequenceNumber) {
        meterReadingRepository
                .findMaxSequenceNumber(tenantId, deviceId)
                .ifPresent(last -> {
                    if (sequenceNumber <= last) {
                        throw new InvalidTelemetryException(
                                "NON_MONOTONIC_SEQUENCE",
                                "sequenceNumber must be greater than the last accepted value (" + last + ")");
                    }
                });
    }
}
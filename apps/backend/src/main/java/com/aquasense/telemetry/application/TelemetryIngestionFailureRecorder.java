package com.aquasense.telemetry.application;

import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureEntity;
import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class TelemetryIngestionFailureRecorder {

    private final TelemetryIngestionFailureRepository failureRepository;

    public TelemetryIngestionFailureRecorder(TelemetryIngestionFailureRepository failureRepository) {
        this.failureRepository = failureRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            UUID deviceId,
            String externalDeviceId,
            String messageId,
            String failureCode,
            String failureDetail) {
        record(deviceId, externalDeviceId, messageId, failureCode, failureDetail, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            UUID deviceId,
            String externalDeviceId,
            String messageId,
            String failureCode,
            String failureDetail,
            Map<String, Object> quarantinePayload) {
        UUID tenantId = TenantContext.requireTenantId();
        TelemetryIngestionFailureEntity failure = new TelemetryIngestionFailureEntity();
        failure.setTenantId(tenantId);
        failure.setDeviceId(deviceId);
        failure.setExternalDeviceId(externalDeviceId);
        failure.setMessageId(messageId);
        failure.setFailureCode(failureCode);
        failure.setFailureDetail(failureDetail);
        failure.setQuarantinePayload(quarantinePayload);
        failure.setReplayStatus(TelemetryIngestionFailureEntity.STATUS_QUARANTINED);
        failureRepository.save(failure);
    }
}
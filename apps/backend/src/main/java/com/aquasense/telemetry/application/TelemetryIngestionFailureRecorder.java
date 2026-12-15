package com.aquasense.telemetry.application;

import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureEntity;
import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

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
        UUID tenantId = TenantContext.requireTenantId();
        TelemetryIngestionFailureEntity failure = new TelemetryIngestionFailureEntity();
        failure.setTenantId(tenantId);
        failure.setDeviceId(deviceId);
        failure.setExternalDeviceId(externalDeviceId);
        failure.setMessageId(messageId);
        failure.setFailureCode(failureCode);
        failure.setFailureDetail(failureDetail);
        failureRepository.save(failure);
    }
}
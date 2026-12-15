package com.aquasense.telemetry.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureEntity;
import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TelemetryIngestionFailureQueryService {

    private final TelemetryIngestionFailureRepository failureRepository;
    private final DeviceQueryApi deviceQueryApi;

    public TelemetryIngestionFailureQueryService(
            TelemetryIngestionFailureRepository failureRepository, DeviceQueryApi deviceQueryApi) {
        this.failureRepository = failureRepository;
        this.deviceQueryApi = deviceQueryApi;
    }

    @Transactional(readOnly = true)
    public Page<TelemetryIngestionFailureEntity> list(UUID deviceId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        if (deviceId != null) {
            deviceQueryApi
                    .findById(tenantId, deviceId)
                    .orElseThrow(() -> new UnknownDeviceException(deviceId.toString()));
            return failureRepository.findByTenantIdAndDeviceIdOrderByReceivedAtDesc(tenantId, deviceId, pageable);
        }
        return failureRepository.findByTenantIdOrderByReceivedAtDesc(tenantId, pageable);
    }
}
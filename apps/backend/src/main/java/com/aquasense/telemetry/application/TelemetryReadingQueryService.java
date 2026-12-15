package com.aquasense.telemetry.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.telemetry.infrastructure.MeterReadingEntity;
import com.aquasense.telemetry.infrastructure.MeterReadingRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TelemetryReadingQueryService {

    private final MeterReadingRepository meterReadingRepository;
    private final DeviceQueryApi deviceQueryApi;

    public TelemetryReadingQueryService(
            MeterReadingRepository meterReadingRepository, DeviceQueryApi deviceQueryApi) {
        this.meterReadingRepository = meterReadingRepository;
        this.deviceQueryApi = deviceQueryApi;
    }

    @Transactional(readOnly = true)
    public Page<MeterReadingEntity> listForDevice(UUID deviceId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        deviceQueryApi
                .findById(tenantId, deviceId)
                .orElseThrow(() -> new UnknownDeviceException(deviceId.toString()));
        return meterReadingRepository.findByTenantIdAndDeviceIdOrderByMeasuredAtDesc(tenantId, deviceId, pageable);
    }
}
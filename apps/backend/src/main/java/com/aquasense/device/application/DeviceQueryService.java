package com.aquasense.device.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.device.infrastructure.DeviceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class DeviceQueryService implements DeviceQueryApi {

    private final DeviceRepository deviceRepository;

    public DeviceQueryService(DeviceRepository deviceRepository) {
        this.deviceRepository = deviceRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DeviceRef> findByExternalDeviceId(UUID tenantId, String externalDeviceId) {
        return deviceRepository
                .findByTenantIdAndExternalDeviceId(tenantId, externalDeviceId)
                .map(this::toRef);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DeviceRef> findById(UUID tenantId, UUID deviceId) {
        return deviceRepository.findByTenantIdAndId(tenantId, deviceId).map(this::toRef);
    }

    private DeviceRef toRef(com.aquasense.device.infrastructure.DeviceEntity d) {
        return new DeviceRef(d.getId(), d.getExternalDeviceId(), d.getStatus());
    }
}
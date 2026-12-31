package com.aquasense.device.application;

import com.aquasense.device.infrastructure.DeviceEntity;
import com.aquasense.device.infrastructure.DeviceModelRepository;
import com.aquasense.device.infrastructure.DeviceRepository;
import com.aquasense.platform.api.TenantWorkloadQuotaApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class DeviceRegistryService {

    public static final String STATUS_REGISTERED = "REGISTERED";

    private final DeviceRepository deviceRepository;
    private final DeviceModelRepository deviceModelRepository;
    private final TenantWorkloadQuotaApi workloadQuotaApi;

    public DeviceRegistryService(
            DeviceRepository deviceRepository,
            DeviceModelRepository deviceModelRepository,
            TenantWorkloadQuotaApi workloadQuotaApi) {
        this.deviceRepository = deviceRepository;
        this.deviceModelRepository = deviceModelRepository;
        this.workloadQuotaApi = workloadQuotaApi;
    }

    @Transactional(readOnly = true)
    public Page<DeviceEntity> listDevices(Pageable pageable) {
        return listDevices(null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<DeviceEntity> listDevices(String q, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return deviceRepository.search(tenantId, q, pageable);
    }

    @Transactional(readOnly = true)
    public DeviceEntity getDevice(UUID deviceId) {
        UUID tenantId = TenantContext.requireTenantId();
        return deviceRepository
                .findByTenantIdAndId(tenantId, deviceId)
                .orElseThrow(() -> new DeviceNotFoundException(deviceId));
    }

    @Transactional
    public DeviceEntity registerDevice(
            UUID deviceModelId,
            String serialNumber,
            String externalDeviceId,
            String firmwareVersion) {
        UUID tenantId = TenantContext.requireTenantId();
        workloadQuotaApi.assertCanAdd(tenantId, TenantWorkloadQuotaApi.WorkloadResource.DEVICES);
        if (!deviceModelRepository.existsById(deviceModelId)) {
            throw new DeviceModelNotFoundException(deviceModelId);
        }
        if (deviceRepository.existsByTenantIdAndSerialNumber(tenantId, serialNumber)) {
            throw new DuplicateDeviceSerialException(serialNumber);
        }
        if (deviceRepository.existsByTenantIdAndExternalDeviceId(tenantId, externalDeviceId)) {
            throw new DuplicateExternalDeviceIdException(externalDeviceId);
        }
        DeviceEntity entity = new DeviceEntity();
        entity.setTenantId(tenantId);
        entity.setDeviceModelId(deviceModelId);
        entity.setSerialNumber(serialNumber);
        entity.setExternalDeviceId(externalDeviceId);
        entity.setFirmwareVersion(firmwareVersion);
        entity.setStatus(STATUS_REGISTERED);
        return deviceRepository.save(entity);
    }

    @Transactional
    public DeviceEntity updateDevice(UUID deviceId, String status, String firmwareVersion) {
        DeviceEntity entity = getDevice(deviceId);
        if (status != null) {
            validateStatus(status);
            entity.setStatus(status);
        }
        if (firmwareVersion != null) {
            entity.setFirmwareVersion(firmwareVersion);
        }
        return entity;
    }

    private static void validateStatus(String status) {
        if (!status.equals("REGISTERED")
                && !status.equals("PROVISIONED")
                && !status.equals("ACTIVE")
                && !status.equals("INACTIVE")
                && !status.equals("DECOMMISSIONED")) {
            throw new IllegalArgumentException("Invalid device status: " + status);
        }
    }
}
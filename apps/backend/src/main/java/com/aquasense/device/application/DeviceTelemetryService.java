package com.aquasense.device.application;

import com.aquasense.device.api.DeviceTelemetryApi;
import com.aquasense.device.infrastructure.DeviceEntity;
import com.aquasense.device.infrastructure.DeviceInstallationRepository;
import com.aquasense.device.infrastructure.DeviceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class DeviceTelemetryService implements DeviceTelemetryApi {

    private final DeviceRepository deviceRepository;
    private final DeviceInstallationRepository installationRepository;

    public DeviceTelemetryService(
            DeviceRepository deviceRepository, DeviceInstallationRepository installationRepository) {
        this.deviceRepository = deviceRepository;
        this.installationRepository = installationRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findActiveInstallationId(UUID tenantId, UUID deviceId) {
        return installationRepository.findByTenantIdAndDeviceIdOrderByInstalledAtDesc(tenantId, deviceId).stream()
                .filter(i -> "ACTIVE".equals(i.getInstallationStatus()))
                .map(i -> i.getId())
                .findFirst();
    }

    @Override
    @Transactional
    public void recordSuccessfulCommunication(UUID tenantId, UUID deviceId, Instant communicatedAt) {
        DeviceEntity device = deviceRepository
                .findByTenantIdAndId(tenantId, deviceId)
                .orElseThrow(() -> new DeviceNotFoundException(deviceId));
        device.setLastSeenAt(communicatedAt);
        if ("REGISTERED".equals(device.getStatus()) || "PROVISIONED".equals(device.getStatus())) {
            device.setStatus("ACTIVE");
        }
    }
}
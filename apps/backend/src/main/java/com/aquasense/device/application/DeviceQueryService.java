package com.aquasense.device.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.device.api.NoActiveMeterOnConnectionException;
import com.aquasense.device.api.UnknownServiceConnectionException;
import com.aquasense.device.application.DeviceInstallationManagementService;
import com.aquasense.device.infrastructure.DeviceInstallationRepository;
import com.aquasense.device.infrastructure.DeviceRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class DeviceQueryService implements DeviceQueryApi {

    private final DeviceRepository deviceRepository;
    private final DeviceInstallationRepository installationRepository;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;

    public DeviceQueryService(
            DeviceRepository deviceRepository,
            DeviceInstallationRepository installationRepository,
            ServiceConnectionQueryApi serviceConnectionQueryApi) {
        this.deviceRepository = deviceRepository;
        this.installationRepository = installationRepository;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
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

    @Override
    @Transactional(readOnly = true)
    public Optional<DeviceRef> findActiveDeviceForServiceConnection(UUID tenantId, UUID serviceConnectionId) {
        if (serviceConnectionQueryApi.findConnection(tenantId, serviceConnectionId).isEmpty()) {
            return Optional.empty();
        }
        var activeInstallation = installationRepository
                .findByTenantIdAndServiceConnectionIdOrderByInstalledAtDesc(tenantId, serviceConnectionId)
                .stream()
                .filter(i -> DeviceInstallationManagementService.STATUS_ACTIVE.equals(i.getInstallationStatus()))
                .findFirst();
        if (activeInstallation.isEmpty()) {
            return Optional.empty();
        }
        return deviceRepository
                .findByTenantIdAndId(tenantId, activeInstallation.get().getDeviceId())
                .map(this::toRef);
    }

    @Override
    @Transactional(readOnly = true)
    public DeviceRef requireActiveDeviceForServiceConnection(UUID tenantId, UUID serviceConnectionId) {
        return findActiveDeviceForServiceConnection(tenantId, serviceConnectionId)
                .orElseThrow(() -> new NoActiveMeterOnConnectionException(serviceConnectionId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DeviceSerialRef> findSerialByDeviceId(UUID tenantId, UUID deviceId) {
        return deviceRepository
                .findByTenantIdAndId(tenantId, deviceId)
                .map(d -> new DeviceSerialRef(d.getId(), d.getSerialNumber(), d.getStatus()));
    }

    @Override
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.read')")
    @Transactional(readOnly = true)
    public Map<UUID, AvailableMeter> findAvailableMeters(Set<UUID> deviceIds) {
        if (deviceIds.isEmpty()) {
            return Map.of();
        }
        if (deviceIds.size() > 100) {
            throw new IllegalArgumentException("At most 100 devices can be checked at once");
        }
        return deviceRepository.findAvailableMeters(TenantContext.requireTenantId(), deviceIds).stream()
                .collect(Collectors.toMap(
                        DeviceRepository.AvailableMeterRow::getId,
                        row -> new AvailableMeter(row.getSerialNumber(), row.getModel())));
    }

    private DeviceRef toRef(com.aquasense.device.infrastructure.DeviceEntity d) {
        return new DeviceRef(d.getId(), d.getExternalDeviceId(), d.getStatus(), d.getLastSeenAt());
    }
}
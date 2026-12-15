package com.aquasense.device.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.infrastructure.DeviceEntity;
import com.aquasense.device.infrastructure.DeviceInstallationEntity;
import com.aquasense.device.infrastructure.DeviceInstallationRepository;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DeviceInstallationManagementService {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_REMOVED = "REMOVED";

    private final DeviceInstallationRepository installationRepository;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final DeviceAccessContext accessContext;
    private final DeviceRegistryService deviceRegistryService;

    public DeviceInstallationManagementService(
            DeviceInstallationRepository installationRepository,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            DeviceAccessContext accessContext,
            DeviceRegistryService deviceRegistryService) {
        this.installationRepository = installationRepository;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.accessContext = accessContext;
        this.deviceRegistryService = deviceRegistryService;
    }

    @Transactional(readOnly = true)
    public List<DeviceInstallationEntity> listForDevice(UUID deviceId) {
        UUID tenantId = TenantContext.requireTenantId();
        deviceRegistryService.getDevice(deviceId);
        return installationRepository.findByTenantIdAndDeviceIdOrderByInstalledAtDesc(tenantId, deviceId);
    }

    @Transactional(readOnly = true)
    public List<DeviceInstallationEntity> listForServiceConnection(UUID serviceConnectionId) {
        UUID tenantId = TenantContext.requireTenantId();
        serviceConnectionQueryApi
                .findConnection(tenantId, serviceConnectionId)
                .orElseThrow(() -> new ServiceConnectionNotFoundForInstallException(serviceConnectionId));
        return installationRepository.findByTenantIdAndServiceConnectionIdOrderByInstalledAtDesc(
                tenantId, serviceConnectionId);
    }

    @Transactional
    public DeviceInstallationEntity install(UUID deviceId, UUID serviceConnectionId, String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = accessContext.requireUserId(tenantId);

        DeviceEntity device = deviceRegistryService.getDevice(deviceId);
        var connection = serviceConnectionQueryApi
                .findConnection(tenantId, serviceConnectionId)
                .orElseThrow(() -> new ServiceConnectionNotFoundForInstallException(serviceConnectionId));

        unitAccessEvaluator.assertCanManage(userId, tenantId, connection.organizationUnitId());

        if (installationRepository.existsByTenantIdAndDeviceIdAndInstallationStatus(
                tenantId, deviceId, STATUS_ACTIVE)) {
            throw new ActiveDeviceInstallationException(deviceId);
        }
        if (installationRepository.existsByTenantIdAndServiceConnectionIdAndInstallationStatus(
                tenantId, serviceConnectionId, STATUS_ACTIVE)) {
            throw new ActiveConnectionInstallationException(serviceConnectionId);
        }

        DeviceInstallationEntity installation = new DeviceInstallationEntity();
        installation.setTenantId(tenantId);
        installation.setDeviceId(device.getId());
        installation.setServiceConnectionId(serviceConnectionId);
        installation.setInstallationStatus(STATUS_ACTIVE);
        installation.setInstalledBy(userId);
        installation.setNotes(notes);
        DeviceInstallationEntity saved = installationRepository.save(installation);

        device.setStatus("ACTIVE");
        return saved;
    }

    @Transactional
    public DeviceInstallationEntity remove(UUID installationId, String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = accessContext.requireUserId(tenantId);

        DeviceInstallationEntity installation = installationRepository
                .findByTenantIdAndId(tenantId, installationId)
                .orElseThrow(() -> new DeviceInstallationNotFoundException(installationId));

        if (!STATUS_ACTIVE.equals(installation.getInstallationStatus())) {
            throw new DeviceInstallationNotActiveException(installationId);
        }

        var connection = serviceConnectionQueryApi
                .findConnection(tenantId, installation.getServiceConnectionId())
                .orElseThrow(() -> new ServiceConnectionNotFoundForInstallException(installation.getServiceConnectionId()));
        unitAccessEvaluator.assertCanManage(userId, tenantId, connection.organizationUnitId());

        installation.setInstallationStatus(STATUS_REMOVED);
        installation.setRemovedAt(Instant.now());
        if (notes != null && !notes.isBlank()) {
            installation.setNotes(notes);
        }
        return installation;
    }
}
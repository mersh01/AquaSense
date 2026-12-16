package com.aquasense.device.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceInstallLocationApi;
import com.aquasense.device.infrastructure.DeviceInstallationRepository;
import com.aquasense.device.infrastructure.DeviceRepository;
import com.aquasense.shared.events.GeographicMapLinkLocationSavedEvent;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Service
public class DeviceInstallLocationService implements DeviceInstallLocationApi {

    private final DeviceRepository deviceRepository;
    private final DeviceInstallationRepository installationRepository;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final ApplicationEventPublisher eventPublisher;

    public DeviceInstallLocationService(
            DeviceRepository deviceRepository,
            DeviceInstallationRepository installationRepository,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            ApplicationEventPublisher eventPublisher) {
        this.deviceRepository = deviceRepository;
        this.installationRepository = installationRepository;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<DeviceMapSyncContext> findMapSyncContext(UUID tenantId, UUID deviceId) {
        return deviceRepository.findByTenantIdAndId(tenantId, deviceId).flatMap(device -> {
            if (device.getInstallLatitude() == null || device.getInstallLongitude() == null) {
                return Optional.empty();
            }
            return resolveActiveInstallationOrgUnit(tenantId, deviceId)
                    .map(orgUnitId -> new DeviceMapSyncContext(
                            device.getId(),
                            device.getSerialNumber(),
                            orgUnitId,
                            device.getInstallLatitude(),
                            device.getInstallLongitude(),
                            device.getInstallLocationSource(),
                            device.getInstallLocationAccuracyMeters()));
        });
    }

    @Override
    @Transactional
    public void updateInstallLocation(
            UUID deviceId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {
        validatePointCoordinates(latitude, longitude);
        UUID tenantId = TenantContext.requireTenantId();
        var device = deviceRepository
                .findByTenantIdAndId(tenantId, deviceId)
                .orElseThrow(() -> new DeviceNotFoundException(deviceId));
        device.setInstallLatitude(latitude);
        device.setInstallLongitude(longitude);
        device.setInstallLocationSource(locationSource);
        device.setInstallLocationAccuracyMeters(accuracyMeters);
        deviceRepository.save(device);
        eventPublisher.publishEvent(new GeographicMapLinkLocationSavedEvent(
                tenantId, GeographicMapLinkLocationSavedEvent.LinkType.DEVICE, deviceId));
    }

    private Optional<UUID> resolveActiveInstallationOrgUnit(UUID tenantId, UUID deviceId) {
        var installation = installationRepository
                .findByTenantIdAndDeviceIdOrderByInstalledAtDesc(tenantId, deviceId)
                .stream()
                .filter(i -> DeviceInstallationManagementService.STATUS_ACTIVE.equals(i.getInstallationStatus()))
                .findFirst();
        if (installation.isEmpty()) {
            return Optional.empty();
        }
        return serviceConnectionQueryApi
                .findConnection(tenantId, installation.get().getServiceConnectionId())
                .map(ServiceConnectionQueryApi.ServiceConnectionRef::organizationUnitId);
    }

    private static void validatePointCoordinates(BigDecimal latitude, BigDecimal longitude) {
        if (latitude == null || longitude == null) {
            throw new IllegalArgumentException("Install location requires latitude and longitude");
        }
        if (latitude.compareTo(BigDecimal.valueOf(-90)) < 0 || latitude.compareTo(BigDecimal.valueOf(90)) > 0) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90");
        }
        if (longitude.compareTo(BigDecimal.valueOf(-180)) < 0 || longitude.compareTo(BigDecimal.valueOf(180)) > 0) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180");
        }
    }
}
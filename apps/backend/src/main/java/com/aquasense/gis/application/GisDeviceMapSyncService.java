package com.aquasense.gis.application;

import com.aquasense.device.api.DeviceInstallLocationApi;
import com.aquasense.gis.infrastructure.GeographicAssetEntity;
import com.aquasense.gis.infrastructure.GeographicAssetLocationHistoryEntity;
import com.aquasense.gis.infrastructure.GeographicAssetRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static com.aquasense.gis.application.GisExceptions.InvalidGeometryException;

@Service
public class GisDeviceMapSyncService {

    private final DeviceInstallLocationApi deviceInstallLocationApi;
    private final GeographicAssetRepository geographicAssetRepository;
    private final GeographicAssetService geographicAssetService;
    private final GisAccessContext gisAccessContext;

    public GisDeviceMapSyncService(
            DeviceInstallLocationApi deviceInstallLocationApi,
            GeographicAssetRepository geographicAssetRepository,
            GeographicAssetService geographicAssetService,
            GisAccessContext gisAccessContext) {
        this.deviceInstallLocationApi = deviceInstallLocationApi;
        this.geographicAssetRepository = geographicAssetRepository;
        this.geographicAssetService = geographicAssetService;
        this.gisAccessContext = gisAccessContext;
    }

    @Transactional
    public GeographicAssetEntity syncDeviceMeter(UUID deviceId) {
        UUID tenantId = TenantContext.requireTenantId();
        gisAccessContext.requireUserId(tenantId);
        DeviceInstallLocationApi.DeviceMapSyncContext context = deviceInstallLocationApi
                .findMapSyncContext(tenantId, deviceId)
                .orElseThrow(() -> new InvalidGeometryException(
                        "Device requires install coordinates and an active installation with organization context"));

        return geographicAssetRepository
                .findByTenantIdAndLinkedDeviceId(tenantId, deviceId)
                .map(existing -> geographicAssetService.updateLocation(
                        existing.getId(),
                        context.latitude(),
                        context.longitude(),
                        context.locationSource() != null ? context.locationSource() : "DEVICE_REGISTRY",
                        context.accuracyMeters(),
                        GeographicAssetLocationHistoryEntity.KIND_UPDATE,
                        "Synced from device registry"))
                .orElseGet(() -> geographicAssetService.createLinkedDeviceMeter(context));
    }
}
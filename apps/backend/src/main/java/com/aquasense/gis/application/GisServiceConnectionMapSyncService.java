package com.aquasense.gis.application;

import com.aquasense.customer.api.ServiceConnectionLocationApi;
import com.aquasense.gis.infrastructure.GeographicAssetEntity;
import com.aquasense.gis.infrastructure.GeographicAssetLocationHistoryEntity;
import com.aquasense.gis.infrastructure.GeographicAssetRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static com.aquasense.gis.application.GisExceptions.InvalidGeometryException;

@Service
public class GisServiceConnectionMapSyncService {

    private final ServiceConnectionLocationApi serviceConnectionLocationApi;
    private final GeographicAssetRepository geographicAssetRepository;
    private final GeographicAssetService geographicAssetService;
    private final GisAccessContext gisAccessContext;

    public GisServiceConnectionMapSyncService(
            ServiceConnectionLocationApi serviceConnectionLocationApi,
            GeographicAssetRepository geographicAssetRepository,
            GeographicAssetService geographicAssetService,
            GisAccessContext gisAccessContext) {
        this.serviceConnectionLocationApi = serviceConnectionLocationApi;
        this.geographicAssetRepository = geographicAssetRepository;
        this.geographicAssetService = geographicAssetService;
        this.gisAccessContext = gisAccessContext;
    }

    @Transactional
    public GeographicAssetEntity syncServiceConnection(UUID serviceConnectionId) {
        UUID tenantId = TenantContext.requireTenantId();
        gisAccessContext.requireUserId(tenantId);
        ServiceConnectionLocationApi.ServiceConnectionMapSyncContext context = serviceConnectionLocationApi
                .findMapSyncContext(tenantId, serviceConnectionId)
                .orElseThrow(() -> new InvalidGeometryException(
                        "Service connection requires service coordinates and organization context"));

        return geographicAssetRepository
                .findByTenantIdAndLinkedServiceConnectionId(tenantId, serviceConnectionId)
                .map(existing -> geographicAssetService.updateLocation(
                        existing.getId(),
                        context.latitude(),
                        context.longitude(),
                        context.locationSource() != null ? context.locationSource() : "SERVICE_CONNECTION",
                        context.accuracyMeters(),
                        GeographicAssetLocationHistoryEntity.KIND_UPDATE,
                        "Synced from service connection location"))
                .orElseGet(() -> geographicAssetService.createLinkedServiceConnection(context));
    }
}
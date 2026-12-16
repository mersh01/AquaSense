package com.aquasense.gis.application;

import com.aquasense.gis.infrastructure.GeographicAssetEntity;
import com.aquasense.gis.infrastructure.GeographicAssetLocationHistoryEntity;
import com.aquasense.gis.infrastructure.GeographicAssetRepository;
import com.aquasense.maintenance.api.WorkOrderLocationApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static com.aquasense.gis.application.GisExceptions.InvalidGeometryException;

@Service
public class GisWorkOrderMapSyncService {

    private final WorkOrderLocationApi workOrderLocationApi;
    private final GeographicAssetRepository geographicAssetRepository;
    private final GeographicAssetService geographicAssetService;
    private final GisAccessContext gisAccessContext;

    public GisWorkOrderMapSyncService(
            WorkOrderLocationApi workOrderLocationApi,
            GeographicAssetRepository geographicAssetRepository,
            GeographicAssetService geographicAssetService,
            GisAccessContext gisAccessContext) {
        this.workOrderLocationApi = workOrderLocationApi;
        this.geographicAssetRepository = geographicAssetRepository;
        this.geographicAssetService = geographicAssetService;
        this.gisAccessContext = gisAccessContext;
    }

    @Transactional
    public GeographicAssetEntity syncWorkOrder(UUID workOrderId) {
        UUID tenantId = TenantContext.requireTenantId();
        gisAccessContext.requireUserId(tenantId);
        WorkOrderLocationApi.WorkOrderMapSyncContext context = workOrderLocationApi
                .findMapSyncContext(tenantId, workOrderId)
                .orElseThrow(() -> new InvalidGeometryException(
                        "Work order requires site coordinates and organization context"));

        return geographicAssetRepository
                .findByTenantIdAndLinkedWorkOrderId(tenantId, workOrderId)
                .map(existing -> geographicAssetService.updateLocation(
                        existing.getId(),
                        context.latitude(),
                        context.longitude(),
                        context.locationSource() != null ? context.locationSource() : "WORK_ORDER",
                        context.accuracyMeters(),
                        GeographicAssetLocationHistoryEntity.KIND_UPDATE,
                        "Synced from work order site location"))
                .orElseGet(() -> geographicAssetService.createLinkedWorkOrder(context));
    }
}
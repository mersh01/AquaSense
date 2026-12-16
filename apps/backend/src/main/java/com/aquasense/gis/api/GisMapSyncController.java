package com.aquasense.gis.api;

import com.aquasense.gis.application.GisDeviceMapSyncService;
import com.aquasense.gis.application.GisWorkOrderMapSyncService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/gis/sync")
public class GisMapSyncController {

    private final GisDeviceMapSyncService gisDeviceMapSyncService;
    private final GisWorkOrderMapSyncService gisWorkOrderMapSyncService;

    public GisMapSyncController(
            GisDeviceMapSyncService gisDeviceMapSyncService,
            GisWorkOrderMapSyncService gisWorkOrderMapSyncService) {
        this.gisDeviceMapSyncService = gisDeviceMapSyncService;
        this.gisWorkOrderMapSyncService = gisWorkOrderMapSyncService;
    }

    @PostMapping("/devices/{deviceId}")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.asset.manage\")")
    GeographicAssetController.AssetResponse syncDevice(@PathVariable UUID deviceId) {
        return GeographicAssetController.AssetResponse.from(
                gisDeviceMapSyncService.syncDeviceMeter(deviceId));
    }

    @PostMapping("/work-orders/{workOrderId}")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.asset.manage\")")
    GeographicAssetController.AssetResponse syncWorkOrder(@PathVariable UUID workOrderId) {
        return GeographicAssetController.AssetResponse.from(
                gisWorkOrderMapSyncService.syncWorkOrder(workOrderId));
    }
}
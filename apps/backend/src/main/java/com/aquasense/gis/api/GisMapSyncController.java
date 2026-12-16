package com.aquasense.gis.api;

import com.aquasense.gis.application.GisDeviceMapSyncService;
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

    public GisMapSyncController(GisDeviceMapSyncService gisDeviceMapSyncService) {
        this.gisDeviceMapSyncService = gisDeviceMapSyncService;
    }

    @PostMapping("/devices/{deviceId}")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.asset.manage\")")
    GeographicAssetController.AssetResponse syncDevice(@PathVariable UUID deviceId) {
        return GeographicAssetController.AssetResponse.from(
                gisDeviceMapSyncService.syncDeviceMeter(deviceId));
    }
}
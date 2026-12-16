package com.aquasense.gis.application;

import com.aquasense.shared.events.GeographicMapLinkLocationSavedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class GisLocationAutoSyncListener {

    private final GisPermissionGate gisPermissionGate;
    private final GisDeviceMapSyncService gisDeviceMapSyncService;
    private final GisWorkOrderMapSyncService gisWorkOrderMapSyncService;
    private final GisServiceConnectionMapSyncService gisServiceConnectionMapSyncService;

    public GisLocationAutoSyncListener(
            GisPermissionGate gisPermissionGate,
            GisDeviceMapSyncService gisDeviceMapSyncService,
            GisWorkOrderMapSyncService gisWorkOrderMapSyncService,
            GisServiceConnectionMapSyncService gisServiceConnectionMapSyncService) {
        this.gisPermissionGate = gisPermissionGate;
        this.gisDeviceMapSyncService = gisDeviceMapSyncService;
        this.gisWorkOrderMapSyncService = gisWorkOrderMapSyncService;
        this.gisServiceConnectionMapSyncService = gisServiceConnectionMapSyncService;
    }

    @EventListener
    public void onGeographicMapLinkLocationSaved(GeographicMapLinkLocationSavedEvent event) {
        if (!gisPermissionGate.currentPrincipalMayManageGisAssets()) {
            return;
        }
        switch (event.linkType()) {
            case DEVICE -> gisDeviceMapSyncService.syncDeviceMeter(event.linkId());
            case WORK_ORDER -> gisWorkOrderMapSyncService.syncWorkOrder(event.linkId());
            case SERVICE_CONNECTION -> gisServiceConnectionMapSyncService.syncServiceConnection(event.linkId());
        }
    }
}
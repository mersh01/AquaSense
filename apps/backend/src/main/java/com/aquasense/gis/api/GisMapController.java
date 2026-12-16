package com.aquasense.gis.api;

import com.aquasense.gis.application.GisMapFeatureService;
import com.aquasense.gis.application.GisMapFeatureService.MapFeatures;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/gis/map")
public class GisMapController {

    private final GisMapFeatureService gisMapFeatureService;

    public GisMapController(GisMapFeatureService gisMapFeatureService) {
        this.gisMapFeatureService = gisMapFeatureService;
    }

    @GetMapping("/features")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.asset.read\")")
    MapFeatures features(
            @RequestParam BigDecimal minLat,
            @RequestParam BigDecimal maxLat,
            @RequestParam BigDecimal minLon,
            @RequestParam BigDecimal maxLon,
            @RequestParam(required = false) UUID organizationUnitId,
            @RequestParam(defaultValue = "true") boolean includeSubtree,
            @RequestParam(required = false) String assetType,
            @RequestParam(defaultValue = "false") boolean cluster,
            @RequestParam(required = false) BigDecimal clusterCellDegrees) {
        return gisMapFeatureService.getMapFeatures(
                minLat,
                maxLat,
                minLon,
                maxLon,
                organizationUnitId,
                includeSubtree,
                assetType,
                cluster,
                clusterCellDegrees);
    }
}
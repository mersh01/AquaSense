package com.aquasense.gis.api;

import com.aquasense.gis.application.GeographicAssetService;
import com.aquasense.gis.infrastructure.GeographicAssetEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/gis/assets")
public class GeographicAssetController {

    private static final int MAX_PAGE_SIZE = 100;

    private final GeographicAssetService geographicAssetService;

    public GeographicAssetController(GeographicAssetService geographicAssetService) {
        this.geographicAssetService = geographicAssetService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.asset.read\")")
    PagedAssetsResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID organizationUnitId,
            @RequestParam(required = false) String assetType,
            @RequestParam(required = false) BigDecimal minLat,
            @RequestParam(required = false) BigDecimal maxLat,
            @RequestParam(required = false) BigDecimal minLon,
            @RequestParam(required = false) BigDecimal maxLon) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(page, safeSize, Sort.by("createdAt").descending());
        Page<GeographicAssetEntity> result;
        if (minLat != null || maxLat != null || minLon != null || maxLon != null) {
            result = geographicAssetService.searchPointsInBoundingBox(
                    minLat, maxLat, minLon, maxLon, organizationUnitId, pageable);
        } else {
            result = geographicAssetService.search(organizationUnitId, assetType, pageable);
        }
        return PagedAssetsResponse.from(result);
    }

    @GetMapping("/{assetId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.asset.read\")")
    AssetResponse get(@PathVariable UUID assetId) {
        return AssetResponse.from(geographicAssetService.get(assetId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.asset.manage\")")
    AssetResponse create(@Valid @RequestBody CreateAssetRequest request) {
        return AssetResponse.from(geographicAssetService.create(
                request.organizationUnitId(),
                request.assetType(),
                request.name(),
                request.geometryType(),
                request.latitude(),
                request.longitude(),
                request.geometryGeojson(),
                request.locationSource(),
                request.accuracyMeters(),
                request.metadata()));
    }

    public record CreateAssetRequest(
            @NotNull UUID organizationUnitId,
            @NotBlank String assetType,
            @NotBlank String name,
            @NotBlank String geometryType,
            BigDecimal latitude,
            BigDecimal longitude,
            Map<String, Object> geometryGeojson,
            String locationSource,
            BigDecimal accuracyMeters,
            Map<String, Object> metadata) {}

    public record AssetResponse(
            UUID id,
            UUID organizationUnitId,
            String assetType,
            String name,
            String geometryType,
            BigDecimal latitude,
            BigDecimal longitude,
            Map<String, Object> geometryGeojson,
            String locationSource,
            BigDecimal accuracyMeters,
            Map<String, Object> metadata,
            Instant createdAt) {
        static AssetResponse from(GeographicAssetEntity entity) {
            return new AssetResponse(
                    entity.getId(),
                    entity.getOrganizationUnitId(),
                    entity.getAssetType(),
                    entity.getName(),
                    entity.getGeometryType(),
                    entity.getLatitude(),
                    entity.getLongitude(),
                    entity.getGeometryGeojson(),
                    entity.getLocationSource(),
                    entity.getAccuracyMeters(),
                    entity.getMetadata(),
                    entity.getCreatedAt());
        }
    }

    public record PagedAssetsResponse(
            List<AssetResponse> content, int page, int size, long totalElements, int totalPages) {
        static PagedAssetsResponse from(Page<GeographicAssetEntity> page) {
            return new PagedAssetsResponse(
                    page.getContent().stream().map(AssetResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}
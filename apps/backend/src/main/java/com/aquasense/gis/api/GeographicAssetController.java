package com.aquasense.gis.api;

import com.aquasense.gis.application.GeographicAssetService;
import com.aquasense.gis.infrastructure.GeographicAssetEntity;
import com.aquasense.gis.infrastructure.GeographicAssetLocationHistoryEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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

    @PatchMapping("/{assetId}/location")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.asset.manage\")")
    AssetResponse updateLocation(@PathVariable UUID assetId, @Valid @RequestBody UpdateLocationRequest request) {
        return AssetResponse.from(geographicAssetService.updateLocation(
                assetId,
                request.latitude(),
                request.longitude(),
                request.locationSource(),
                request.accuracyMeters(),
                request.changeKind(),
                request.notes()));
    }

    @GetMapping("/{assetId}/location-history")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission(\"gis.asset.read\")")
    PagedLocationHistoryResponse locationHistory(
            @PathVariable UUID assetId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(page, safeSize);
        return PagedLocationHistoryResponse.from(geographicAssetService.listLocationHistory(assetId, pageable));
    }

    public record UpdateLocationRequest(
            @NotNull BigDecimal latitude,
            @NotNull BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters,
            String changeKind,
            String notes) {}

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

    public record LocationHistoryResponse(
            UUID id,
            Instant changedAt,
            UUID changedByUserId,
            String changeKind,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters,
            String notes) {
        static LocationHistoryResponse from(GeographicAssetLocationHistoryEntity entity) {
            return new LocationHistoryResponse(
                    entity.getId(),
                    entity.getChangedAt(),
                    entity.getChangedByUserId(),
                    entity.getChangeKind(),
                    entity.getLatitude(),
                    entity.getLongitude(),
                    entity.getLocationSource(),
                    entity.getAccuracyMeters(),
                    entity.getNotes());
        }
    }

    public record PagedLocationHistoryResponse(
            List<LocationHistoryResponse> content, int page, int size, long totalElements, int totalPages) {
        static PagedLocationHistoryResponse from(Page<GeographicAssetLocationHistoryEntity> page) {
            return new PagedLocationHistoryResponse(
                    page.getContent().stream().map(LocationHistoryResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}
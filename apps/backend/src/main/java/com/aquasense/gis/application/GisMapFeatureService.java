package com.aquasense.gis.application;

import com.aquasense.gis.infrastructure.GeographicAssetEntity;
import com.aquasense.gis.infrastructure.GeographicAssetRepository;
import com.aquasense.gis.infrastructure.ServiceBoundaryEntity;
import com.aquasense.gis.infrastructure.ServiceBoundaryRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.aquasense.gis.application.GisExceptions.InvalidGeometryException;

@Service
public class GisMapFeatureService {

    static final int MAX_MAP_POINTS = 500;

    private final GeographicAssetRepository geographicAssetRepository;
    private final ServiceBoundaryRepository serviceBoundaryRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final GisAccessContext gisAccessContext;

    public GisMapFeatureService(
            GeographicAssetRepository geographicAssetRepository,
            ServiceBoundaryRepository serviceBoundaryRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            GisAccessContext gisAccessContext) {
        this.geographicAssetRepository = geographicAssetRepository;
        this.serviceBoundaryRepository = serviceBoundaryRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.gisAccessContext = gisAccessContext;
    }

    @Transactional(readOnly = true)
    public MapFeatures getMapFeatures(
            BigDecimal minLat,
            BigDecimal maxLat,
            BigDecimal minLon,
            BigDecimal maxLon,
            UUID organizationUnitId,
            boolean includeSubtree,
            String assetType,
            boolean cluster,
            BigDecimal clusterCellDegrees) {
        validateBoundingBox(minLat, maxLat, minLon, maxLon);
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);

        List<UUID> scopeOrgUnits = resolveScopedOrgUnits(tenantId, userId, organizationUnitId, includeSubtree);
        if (scopeOrgUnits.isEmpty()) {
            return new MapFeatures(
                    minLat,
                    maxLat,
                    minLon,
                    maxLon,
                    organizationUnitId,
                    includeSubtree,
                    List.of(),
                    List.of(),
                    List.of());
        }
        List<GeographicAssetEntity> candidates =
                geographicAssetRepository.findPointsInBoundingBoxForOrgUnits(
                        tenantId, minLat, maxLat, minLon, maxLon, scopeOrgUnits);
        List<GeographicAssetEntity> authorized = filterAuthorizedPoints(userId, tenantId, candidates);
        if (assetType != null && !assetType.isBlank()) {
            authorized = authorized.stream()
                    .filter(asset -> assetType.equals(asset.getAssetType()))
                    .toList();
        }
        if (authorized.size() > MAX_MAP_POINTS) {
            throw new InvalidGeometryException(
                    "Map query matched too many points (" + authorized.size() + "); narrow the bounding box");
        }

        BigDecimal cell = clusterCellDegrees != null ? clusterCellDegrees : new BigDecimal("0.02");
        List<MapPoint> points;
        List<MapCluster> clusters;
        if (cluster) {
            ClusterResult clustered = clusterPoints(authorized, cell);
            points = clustered.singletons();
            clusters = clustered.clusters();
        } else {
            points = authorized.stream().map(MapPoint::from).toList();
            clusters = List.of();
        }

        List<ServiceBoundaryEntity> boundaries =
                serviceBoundaryRepository.findByTenantIdAndOrganizationUnitIdIn(tenantId, scopeOrgUnits);
        boundaries = filterAuthorizedBoundaries(userId, tenantId, boundaries);

        return new MapFeatures(
                minLat,
                maxLat,
                minLon,
                maxLon,
                organizationUnitId,
                includeSubtree,
                points,
                clusters,
                boundaries.stream().map(MapBoundary::from).toList());
    }

    private List<UUID> resolveScopedOrgUnits(
            UUID tenantId, UUID userId, UUID organizationUnitId, boolean includeSubtree) {
        if (organizationUnitId != null) {
            if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
                throw new InvalidGeometryException("Organization unit not found in tenant");
            }
            unitAccessEvaluator.assertCanRead(userId, tenantId, organizationUnitId);
            if (includeSubtree) {
                return organizationHierarchyApi.collectSelfAndDescendantUnitIds(tenantId, organizationUnitId);
            }
            return List.of(organizationUnitId);
        }
        List<UUID> allUnits = organizationHierarchyApi.listAllUnitIdsInTenant(tenantId);
        return unitAccessEvaluator.filterReadableUnits(userId, tenantId, allUnits);
    }

    private List<GeographicAssetEntity> filterAuthorizedPoints(
            UUID userId, UUID tenantId, List<GeographicAssetEntity> candidates) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<UUID> unitIds = candidates.stream()
                .map(GeographicAssetEntity::getOrganizationUnitId)
                .distinct()
                .toList();
        Set<UUID> readable = new HashSet<>(unitAccessEvaluator.filterReadableUnits(userId, tenantId, unitIds));
        return candidates.stream()
                .filter(asset -> readable.contains(asset.getOrganizationUnitId()))
                .toList();
    }

    private List<ServiceBoundaryEntity> filterAuthorizedBoundaries(
            UUID userId, UUID tenantId, List<ServiceBoundaryEntity> boundaries) {
        if (boundaries.isEmpty()) {
            return List.of();
        }
        List<UUID> unitIds = boundaries.stream()
                .map(ServiceBoundaryEntity::getOrganizationUnitId)
                .distinct()
                .toList();
        Set<UUID> readable = new HashSet<>(unitAccessEvaluator.filterReadableUnits(userId, tenantId, unitIds));
        return boundaries.stream()
                .filter(boundary -> readable.contains(boundary.getOrganizationUnitId()))
                .toList();
    }

    private ClusterResult clusterPoints(List<GeographicAssetEntity> assets, BigDecimal cellDegrees) {
        Map<String, List<GeographicAssetEntity>> buckets = new HashMap<>();
        for (GeographicAssetEntity asset : assets) {
            String key = gridKey(asset.getLatitude(), asset.getLongitude(), cellDegrees);
            buckets.computeIfAbsent(key, ignored -> new ArrayList<>()).add(asset);
        }
        List<MapPoint> singletons = new ArrayList<>();
        List<MapCluster> clusters = new ArrayList<>();
        for (List<GeographicAssetEntity> bucket : buckets.values()) {
            if (bucket.size() == 1) {
                singletons.add(MapPoint.from(bucket.getFirst()));
                continue;
            }
            BigDecimal sumLat = BigDecimal.ZERO;
            BigDecimal sumLon = BigDecimal.ZERO;
            for (GeographicAssetEntity asset : bucket) {
                sumLat = sumLat.add(asset.getLatitude());
                sumLon = sumLon.add(asset.getLongitude());
            }
            BigDecimal count = BigDecimal.valueOf(bucket.size());
            clusters.add(new MapCluster(
                    sumLat.divide(count, 7, RoundingMode.HALF_UP),
                    sumLon.divide(count, 7, RoundingMode.HALF_UP),
                    bucket.size(),
                    bucket.stream().map(GeographicAssetEntity::getId).toList()));
        }
        return new ClusterResult(singletons, clusters);
    }

    private static String gridKey(BigDecimal lat, BigDecimal lon, BigDecimal cellDegrees) {
        long latCell = lat.divide(cellDegrees, 0, RoundingMode.FLOOR).longValue();
        long lonCell = lon.divide(cellDegrees, 0, RoundingMode.FLOOR).longValue();
        return latCell + ":" + lonCell;
    }

    private void validateBoundingBox(
            BigDecimal minLat, BigDecimal maxLat, BigDecimal minLon, BigDecimal maxLon) {
        if (minLat == null || maxLat == null || minLon == null || maxLon == null) {
            throw new InvalidGeometryException("Bounding box requires minLat, maxLat, minLon, and maxLon");
        }
        if (minLat.compareTo(maxLat) > 0 || minLon.compareTo(maxLon) > 0) {
            throw new InvalidGeometryException("Bounding box min values must not exceed max values");
        }
    }

    private record ClusterResult(List<MapPoint> singletons, List<MapCluster> clusters) {}

    public record MapPoint(
            UUID id,
            UUID organizationUnitId,
            String assetType,
            String name,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {
        static MapPoint from(GeographicAssetEntity entity) {
            return new MapPoint(
                    entity.getId(),
                    entity.getOrganizationUnitId(),
                    entity.getAssetType(),
                    entity.getName(),
                    entity.getLatitude(),
                    entity.getLongitude(),
                    entity.getLocationSource(),
                    entity.getAccuracyMeters());
        }
    }

    public record MapCluster(BigDecimal latitude, BigDecimal longitude, int pointCount, List<UUID> assetIds) {}

    public record MapBoundary(
            UUID id, UUID organizationUnitId, String name, Map<String, Object> boundaryGeojson) {
        static MapBoundary from(ServiceBoundaryEntity entity) {
            return new MapBoundary(
                    entity.getId(),
                    entity.getOrganizationUnitId(),
                    entity.getName(),
                    entity.getBoundaryGeojson());
        }
    }

    public record MapFeatures(
            BigDecimal minLat,
            BigDecimal maxLat,
            BigDecimal minLon,
            BigDecimal maxLon,
            UUID organizationUnitId,
            boolean includeSubtree,
            List<MapPoint> points,
            List<MapCluster> clusters,
            List<MapBoundary> boundaries) {}
}
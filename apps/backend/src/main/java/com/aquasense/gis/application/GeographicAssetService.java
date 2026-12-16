package com.aquasense.gis.application;

import com.aquasense.gis.infrastructure.GeographicAssetEntity;
import com.aquasense.gis.infrastructure.GeographicAssetRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static com.aquasense.gis.application.GisExceptions.GeographicAssetNotFoundException;
import static com.aquasense.gis.application.GisExceptions.InvalidGeometryException;

@Service
public class GeographicAssetService {

    private final GeographicAssetRepository geographicAssetRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final GisAccessContext gisAccessContext;
    private final ObjectMapper objectMapper;

    public GeographicAssetService(
            GeographicAssetRepository geographicAssetRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            GisAccessContext gisAccessContext,
            ObjectMapper objectMapper) {
        this.geographicAssetRepository = geographicAssetRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.gisAccessContext = gisAccessContext;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Page<GeographicAssetEntity> search(
            UUID organizationUnitId, String assetType, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        if (organizationUnitId != null) {
            assertOrgReadable(userId, tenantId, organizationUnitId);
        }
        return geographicAssetRepository.search(tenantId, organizationUnitId, assetType, pageable);
    }

    @Transactional(readOnly = true)
    public Page<GeographicAssetEntity> searchPointsInBoundingBox(
            BigDecimal minLat,
            BigDecimal maxLat,
            BigDecimal minLon,
            BigDecimal maxLon,
            UUID organizationUnitId,
            Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        validateBoundingBox(minLat, maxLat, minLon, maxLon);
        if (organizationUnitId != null) {
            assertOrgReadable(userId, tenantId, organizationUnitId);
        }
        return geographicAssetRepository.searchPointsInBoundingBox(
                tenantId, minLat, maxLat, minLon, maxLon, organizationUnitId, pageable);
    }

    @Transactional(readOnly = true)
    public GeographicAssetEntity get(UUID assetId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        GeographicAssetEntity asset = geographicAssetRepository
                .findByTenantIdAndId(tenantId, assetId)
                .orElseThrow(() -> new GeographicAssetNotFoundException(assetId));
        assertOrgReadable(userId, tenantId, asset.getOrganizationUnitId());
        return asset;
    }

    @Transactional
    public GeographicAssetEntity create(
            UUID organizationUnitId,
            String assetType,
            String name,
            String geometryType,
            BigDecimal latitude,
            BigDecimal longitude,
            Map<String, Object> geometryGeojson,
            String locationSource,
            BigDecimal accuracyMeters,
            Map<String, Object> metadata) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        assertOrgManageable(userId, tenantId, organizationUnitId);
        validateGeometry(geometryType, latitude, longitude, geometryGeojson);

        GeographicAssetEntity entity = new GeographicAssetEntity();
        entity.setTenantId(tenantId);
        entity.setOrganizationUnitId(organizationUnitId);
        entity.setAssetType(assetType);
        entity.setName(name);
        entity.setGeometryType(geometryType);
        entity.setLatitude(latitude);
        entity.setLongitude(longitude);
        entity.setGeometryGeojson(geometryGeojson);
        entity.setLocationSource(locationSource);
        entity.setAccuracyMeters(accuracyMeters);
        entity.setMetadata(metadata);
        return geographicAssetRepository.save(entity);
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

    private void validateGeometry(
            String geometryType,
            BigDecimal latitude,
            BigDecimal longitude,
            Map<String, Object> geometryGeojson) {
        if (!GeographicAssetEntity.GEOMETRY_POINT.equals(geometryType)
                && !GeographicAssetEntity.GEOMETRY_LINESTRING.equals(geometryType)
                && !GeographicAssetEntity.GEOMETRY_POLYGON.equals(geometryType)) {
            throw new InvalidGeometryException("Unsupported geometry type: " + geometryType);
        }
        if (GeographicAssetEntity.GEOMETRY_POINT.equals(geometryType)) {
            GeoJsonGeometryValidator.validatePointCoordinates(latitude, longitude);
            return;
        }
        if (geometryGeojson == null || geometryGeojson.isEmpty()) {
            throw new InvalidGeometryException(geometryType + " geometry requires geometryGeojson");
        }
        JsonNode node = objectMapper.valueToTree(geometryGeojson);
        if (GeographicAssetEntity.GEOMETRY_LINESTRING.equals(geometryType)) {
            GeoJsonGeometryValidator.validateLineString(node);
        } else {
            GeoJsonGeometryValidator.validatePolygon(node);
        }
    }

    private void assertOrgReadable(UUID userId, UUID tenantId, UUID organizationUnitId) {
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidGeometryException("Organization unit not found in tenant");
        }
        unitAccessEvaluator.assertCanRead(userId, tenantId, organizationUnitId);
    }

    private void assertOrgManageable(UUID userId, UUID tenantId, UUID organizationUnitId) {
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidGeometryException("Organization unit not found in tenant");
        }
        unitAccessEvaluator.assertCanManage(userId, tenantId, organizationUnitId);
    }
}
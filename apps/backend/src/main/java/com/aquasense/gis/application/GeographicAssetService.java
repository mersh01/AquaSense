package com.aquasense.gis.application;

import com.aquasense.customer.api.ServiceConnectionLocationApi;
import com.aquasense.device.api.DeviceInstallLocationApi;
import com.aquasense.maintenance.api.WorkOrderLocationApi;
import com.aquasense.gis.infrastructure.GeographicAssetEntity;
import com.aquasense.gis.infrastructure.GeographicAssetLocationHistoryEntity;
import com.aquasense.gis.infrastructure.GeographicAssetLocationHistoryRepository;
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
    private final GeographicAssetLocationHistoryRepository locationHistoryRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final GisAccessContext gisAccessContext;
    private final ObjectMapper objectMapper;

    public GeographicAssetService(
            GeographicAssetRepository geographicAssetRepository,
            GeographicAssetLocationHistoryRepository locationHistoryRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            GisAccessContext gisAccessContext,
            ObjectMapper objectMapper) {
        this.geographicAssetRepository = geographicAssetRepository;
        this.locationHistoryRepository = locationHistoryRepository;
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
        GeographicAssetEntity saved = geographicAssetRepository.save(entity);
        recordLocationHistory(
                saved,
                userId,
                GeographicAssetLocationHistoryEntity.KIND_INITIAL,
                saved.getLatitude(),
                saved.getLongitude(),
                saved.getLocationSource(),
                saved.getAccuracyMeters(),
                saved.getGeometryGeojson(),
                null);
        return saved;
    }

    @Transactional
    public GeographicAssetEntity createLinkedDeviceMeter(DeviceInstallLocationApi.DeviceMapSyncContext context) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        assertOrgManageable(userId, tenantId, context.organizationUnitId());
        String locationSource =
                context.locationSource() != null ? context.locationSource() : "DEVICE_REGISTRY";
        GeographicAssetEntity entity = new GeographicAssetEntity();
        entity.setTenantId(tenantId);
        entity.setOrganizationUnitId(context.organizationUnitId());
        entity.setAssetType("METER");
        entity.setName("Meter " + context.serialNumber());
        entity.setGeometryType(GeographicAssetEntity.GEOMETRY_POINT);
        entity.setLatitude(context.latitude());
        entity.setLongitude(context.longitude());
        entity.setLocationSource(locationSource);
        entity.setAccuracyMeters(context.accuracyMeters());
        entity.setLinkedDeviceId(context.deviceId());
        validateGeometry(
                GeographicAssetEntity.GEOMETRY_POINT,
                context.latitude(),
                context.longitude(),
                null);
        GeographicAssetEntity saved = geographicAssetRepository.save(entity);
        recordLocationHistory(
                saved,
                userId,
                GeographicAssetLocationHistoryEntity.KIND_INITIAL,
                saved.getLatitude(),
                saved.getLongitude(),
                saved.getLocationSource(),
                saved.getAccuracyMeters(),
                null,
                "Synced from device registry");
        return saved;
    }

    @Transactional
    public GeographicAssetEntity createLinkedWorkOrder(WorkOrderLocationApi.WorkOrderMapSyncContext context) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        assertOrgManageable(userId, tenantId, context.organizationUnitId());
        String locationSource =
                context.locationSource() != null ? context.locationSource() : "WORK_ORDER";
        GeographicAssetEntity entity = new GeographicAssetEntity();
        entity.setTenantId(tenantId);
        entity.setOrganizationUnitId(context.organizationUnitId());
        entity.setAssetType("WORK_ORDER");
        entity.setName(context.displayName());
        entity.setGeometryType(GeographicAssetEntity.GEOMETRY_POINT);
        entity.setLatitude(context.latitude());
        entity.setLongitude(context.longitude());
        entity.setLocationSource(locationSource);
        entity.setAccuracyMeters(context.accuracyMeters());
        entity.setLinkedWorkOrderId(context.workOrderId());
        validateGeometry(
                GeographicAssetEntity.GEOMETRY_POINT,
                context.latitude(),
                context.longitude(),
                null);
        GeographicAssetEntity saved = geographicAssetRepository.save(entity);
        recordLocationHistory(
                saved,
                userId,
                GeographicAssetLocationHistoryEntity.KIND_INITIAL,
                saved.getLatitude(),
                saved.getLongitude(),
                saved.getLocationSource(),
                saved.getAccuracyMeters(),
                null,
                "Synced from work order site location");
        return saved;
    }

    @Transactional
    public GeographicAssetEntity createLinkedServiceConnection(
            ServiceConnectionLocationApi.ServiceConnectionMapSyncContext context) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        assertOrgManageable(userId, tenantId, context.organizationUnitId());
        String locationSource =
                context.locationSource() != null ? context.locationSource() : "SERVICE_CONNECTION";
        GeographicAssetEntity entity = new GeographicAssetEntity();
        entity.setTenantId(tenantId);
        entity.setOrganizationUnitId(context.organizationUnitId());
        entity.setAssetType("SERVICE_CONNECTION");
        entity.setName("Connection " + context.connectionNumber());
        entity.setGeometryType(GeographicAssetEntity.GEOMETRY_POINT);
        entity.setLatitude(context.latitude());
        entity.setLongitude(context.longitude());
        entity.setLocationSource(locationSource);
        entity.setAccuracyMeters(context.accuracyMeters());
        entity.setLinkedServiceConnectionId(context.serviceConnectionId());
        validateGeometry(
                GeographicAssetEntity.GEOMETRY_POINT,
                context.latitude(),
                context.longitude(),
                null);
        GeographicAssetEntity saved = geographicAssetRepository.save(entity);
        recordLocationHistory(
                saved,
                userId,
                GeographicAssetLocationHistoryEntity.KIND_INITIAL,
                saved.getLatitude(),
                saved.getLongitude(),
                saved.getLocationSource(),
                saved.getAccuracyMeters(),
                null,
                "Synced from service connection location");
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<GeographicAssetLocationHistoryEntity> listLocationHistory(UUID assetId, Pageable pageable) {
        GeographicAssetEntity asset = get(assetId);
        UUID tenantId = TenantContext.requireTenantId();
        return locationHistoryRepository.findByTenantIdAndGeographicAssetIdOrderByChangedAtDesc(
                tenantId, asset.getId(), pageable);
    }

    @Transactional
    public GeographicAssetEntity updateLocation(
            UUID assetId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters,
            String changeKind,
            String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = gisAccessContext.requireUserId(tenantId);
        GeographicAssetEntity asset = geographicAssetRepository
                .findByTenantIdAndId(tenantId, assetId)
                .orElseThrow(() -> new GeographicAssetNotFoundException(assetId));
        assertOrgManageable(userId, tenantId, asset.getOrganizationUnitId());
        if (!GeographicAssetEntity.GEOMETRY_POINT.equals(asset.getGeometryType())) {
            throw new InvalidGeometryException("Location update is only supported for POINT assets");
        }
        GeoJsonGeometryValidator.validatePointCoordinates(latitude, longitude);
        String kind = normalizeChangeKind(changeKind);

        asset.setLatitude(latitude);
        asset.setLongitude(longitude);
        if (locationSource != null) {
            asset.setLocationSource(locationSource);
        }
        if (accuracyMeters != null) {
            asset.setAccuracyMeters(accuracyMeters);
        }
        GeographicAssetEntity saved = geographicAssetRepository.save(asset);
        recordLocationHistory(
                saved,
                userId,
                kind,
                latitude,
                longitude,
                saved.getLocationSource(),
                saved.getAccuracyMeters(),
                null,
                notes);
        return saved;
    }

    private String normalizeChangeKind(String changeKind) {
        if (changeKind == null || changeKind.isBlank()) {
            return GeographicAssetLocationHistoryEntity.KIND_UPDATE;
        }
        String upper = changeKind.trim().toUpperCase();
        if (!GeographicAssetLocationHistoryEntity.KIND_UPDATE.equals(upper)
                && !GeographicAssetLocationHistoryEntity.KIND_CORRECTION.equals(upper)) {
            throw new InvalidGeometryException("changeKind must be UPDATE or CORRECTION");
        }
        return upper;
    }

    private void recordLocationHistory(
            GeographicAssetEntity asset,
            UUID actorUserId,
            String changeKind,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters,
            Map<String, Object> geometryGeojson,
            String notes) {
        GeographicAssetLocationHistoryEntity row = new GeographicAssetLocationHistoryEntity();
        row.setTenantId(asset.getTenantId());
        row.setGeographicAssetId(asset.getId());
        row.setChangedByUserId(actorUserId);
        row.setChangeKind(changeKind);
        row.setLatitude(latitude);
        row.setLongitude(longitude);
        row.setLocationSource(locationSource);
        row.setAccuracyMeters(accuracyMeters);
        row.setGeometryGeojson(geometryGeojson);
        row.setNotes(notes);
        locationHistoryRepository.save(row);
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
package com.aquasense.gis.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "geographic_assets")
public class GeographicAssetEntity {

    public static final String GEOMETRY_POINT = "POINT";
    public static final String GEOMETRY_LINESTRING = "LINESTRING";
    public static final String GEOMETRY_POLYGON = "POLYGON";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "organization_unit_id", nullable = false)
    private UUID organizationUnitId;

    @Column(name = "asset_type", nullable = false, length = 100)
    private String assetType;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(name = "geometry_type", nullable = false, length = 20)
    private String geometryType;

    private BigDecimal latitude;

    private BigDecimal longitude;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "geometry_geojson", columnDefinition = "jsonb")
    private Map<String, Object> geometryGeojson;

    @Column(name = "location_source", length = 50)
    private String locationSource;

    @Column(name = "accuracy_meters")
    private BigDecimal accuracyMeters;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    @Column(name = "linked_device_id")
    private UUID linkedDeviceId;

    @Column(name = "linked_work_order_id")
    private UUID linkedWorkOrderId;

    @Column(name = "linked_service_connection_id")
    private UUID linkedServiceConnectionId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public UUID getOrganizationUnitId() {
        return organizationUnitId;
    }

    public void setOrganizationUnitId(UUID organizationUnitId) {
        this.organizationUnitId = organizationUnitId;
    }

    public String getAssetType() {
        return assetType;
    }

    public void setAssetType(String assetType) {
        this.assetType = assetType;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getGeometryType() {
        return geometryType;
    }

    public void setGeometryType(String geometryType) {
        this.geometryType = geometryType;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public Map<String, Object> getGeometryGeojson() {
        return geometryGeojson;
    }

    public void setGeometryGeojson(Map<String, Object> geometryGeojson) {
        this.geometryGeojson = geometryGeojson;
    }

    public String getLocationSource() {
        return locationSource;
    }

    public void setLocationSource(String locationSource) {
        this.locationSource = locationSource;
    }

    public BigDecimal getAccuracyMeters() {
        return accuracyMeters;
    }

    public void setAccuracyMeters(BigDecimal accuracyMeters) {
        this.accuracyMeters = accuracyMeters;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, Object> metadata) {
        this.metadata = metadata;
    }

    public UUID getLinkedDeviceId() {
        return linkedDeviceId;
    }

    public void setLinkedDeviceId(UUID linkedDeviceId) {
        this.linkedDeviceId = linkedDeviceId;
    }

    public UUID getLinkedWorkOrderId() {
        return linkedWorkOrderId;
    }

    public void setLinkedWorkOrderId(UUID linkedWorkOrderId) {
        this.linkedWorkOrderId = linkedWorkOrderId;
    }

    public UUID getLinkedServiceConnectionId() {
        return linkedServiceConnectionId;
    }

    public void setLinkedServiceConnectionId(UUID linkedServiceConnectionId) {
        this.linkedServiceConnectionId = linkedServiceConnectionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
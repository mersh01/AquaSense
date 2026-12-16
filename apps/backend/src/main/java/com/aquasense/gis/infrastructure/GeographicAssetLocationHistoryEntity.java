package com.aquasense.gis.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "geographic_asset_location_history")
public class GeographicAssetLocationHistoryEntity {

    public static final String KIND_INITIAL = "INITIAL";
    public static final String KIND_UPDATE = "UPDATE";
    public static final String KIND_CORRECTION = "CORRECTION";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "geographic_asset_id", nullable = false)
    private UUID geographicAssetId;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    @Column(name = "changed_by_user_id")
    private UUID changedByUserId;

    @Column(name = "change_kind", nullable = false, length = 30)
    private String changeKind;

    private BigDecimal latitude;

    private BigDecimal longitude;

    @Column(name = "location_source", length = 50)
    private String locationSource;

    @Column(name = "accuracy_meters")
    private BigDecimal accuracyMeters;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "geometry_geojson", columnDefinition = "jsonb")
    private Map<String, Object> geometryGeojson;

    @Column(length = 500)
    private String notes;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (changedAt == null) {
            changedAt = Instant.now();
        }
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

    public UUID getGeographicAssetId() {
        return geographicAssetId;
    }

    public void setGeographicAssetId(UUID geographicAssetId) {
        this.geographicAssetId = geographicAssetId;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public void setChangedAt(Instant changedAt) {
        this.changedAt = changedAt;
    }

    public UUID getChangedByUserId() {
        return changedByUserId;
    }

    public void setChangedByUserId(UUID changedByUserId) {
        this.changedByUserId = changedByUserId;
    }

    public String getChangeKind() {
        return changeKind;
    }

    public void setChangeKind(String changeKind) {
        this.changeKind = changeKind;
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

    public Map<String, Object> getGeometryGeojson() {
        return geometryGeojson;
    }

    public void setGeometryGeojson(Map<String, Object> geometryGeojson) {
        this.geometryGeojson = geometryGeojson;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
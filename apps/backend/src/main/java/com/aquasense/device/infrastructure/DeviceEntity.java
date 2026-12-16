package com.aquasense.device.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "devices")
public class DeviceEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "device_model_id", nullable = false)
    private UUID deviceModelId;

    @Column(name = "serial_number", nullable = false, length = 150)
    private String serialNumber;

    @Column(name = "external_device_id", nullable = false, length = 150)
    private String externalDeviceId;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(name = "firmware_version", length = 100)
    private String firmwareVersion;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "install_latitude")
    private BigDecimal installLatitude;

    @Column(name = "install_longitude")
    private BigDecimal installLongitude;

    @Column(name = "install_location_source", length = 50)
    private String installLocationSource;

    @Column(name = "install_location_accuracy_meters")
    private BigDecimal installLocationAccuracyMeters;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        Instant now = Instant.now();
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

    public UUID getDeviceModelId() {
        return deviceModelId;
    }

    public void setDeviceModelId(UUID deviceModelId) {
        this.deviceModelId = deviceModelId;
    }

    public String getSerialNumber() {
        return serialNumber;
    }

    public void setSerialNumber(String serialNumber) {
        this.serialNumber = serialNumber;
    }

    public String getExternalDeviceId() {
        return externalDeviceId;
    }

    public void setExternalDeviceId(String externalDeviceId) {
        this.externalDeviceId = externalDeviceId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getFirmwareVersion() {
        return firmwareVersion;
    }

    public void setFirmwareVersion(String firmwareVersion) {
        this.firmwareVersion = firmwareVersion;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public BigDecimal getInstallLatitude() {
        return installLatitude;
    }

    public void setInstallLatitude(BigDecimal installLatitude) {
        this.installLatitude = installLatitude;
    }

    public BigDecimal getInstallLongitude() {
        return installLongitude;
    }

    public void setInstallLongitude(BigDecimal installLongitude) {
        this.installLongitude = installLongitude;
    }

    public String getInstallLocationSource() {
        return installLocationSource;
    }

    public void setInstallLocationSource(String installLocationSource) {
        this.installLocationSource = installLocationSource;
    }

    public BigDecimal getInstallLocationAccuracyMeters() {
        return installLocationAccuracyMeters;
    }

    public void setInstallLocationAccuracyMeters(BigDecimal installLocationAccuracyMeters) {
        this.installLocationAccuracyMeters = installLocationAccuracyMeters;
    }
}
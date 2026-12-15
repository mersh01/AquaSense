package com.aquasense.device.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "device_installations")
public class DeviceInstallationEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "device_id", nullable = false)
    private UUID deviceId;

    @Column(name = "service_connection_id", nullable = false)
    private UUID serviceConnectionId;

    @Column(name = "installed_at", nullable = false)
    private Instant installedAt;

    @Column(name = "removed_at")
    private Instant removedAt;

    @Column(name = "installation_status", nullable = false, length = 30)
    private String installationStatus;

    @Column(name = "installed_by")
    private UUID installedBy;

    @Column
    private String notes;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (installedAt == null) {
            installedAt = Instant.now();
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

    public UUID getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(UUID deviceId) {
        this.deviceId = deviceId;
    }

    public UUID getServiceConnectionId() {
        return serviceConnectionId;
    }

    public void setServiceConnectionId(UUID serviceConnectionId) {
        this.serviceConnectionId = serviceConnectionId;
    }

    public String getInstallationStatus() {
        return installationStatus;
    }

    public void setInstallationStatus(String installationStatus) {
        this.installationStatus = installationStatus;
    }

    public UUID getInstalledBy() {
        return installedBy;
    }

    public void setInstalledBy(UUID installedBy) {
        this.installedBy = installedBy;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Instant getInstalledAt() {
        return installedAt;
    }

    public void setRemovedAt(Instant removedAt) {
        this.removedAt = removedAt;
    }
}
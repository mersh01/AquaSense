package com.aquasense.device.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "device_credentials")
public class DeviceCredentialEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "device_id", nullable = false)
    private UUID deviceId;

    @Column(name = "credential_type", nullable = false, length = 50)
    private String credentialType;

    @Column(name = "secret_reference", nullable = false, length = 255)
    private String secretReference;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = Instant.now();
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDeviceId() {
        return deviceId;
    }

    public String getCredentialType() {
        return credentialType;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public void setDeviceId(UUID deviceId) {
        this.deviceId = deviceId;
    }

    public void setCredentialType(String credentialType) {
        this.credentialType = credentialType;
    }

    public void setSecretReference(String secretReference) {
        this.secretReference = secretReference;
    }

    public void setRevokedAt(java.time.Instant revokedAt) {
        this.revokedAt = revokedAt;
    }

    public String getSecretReference() {
        return secretReference;
    }
}
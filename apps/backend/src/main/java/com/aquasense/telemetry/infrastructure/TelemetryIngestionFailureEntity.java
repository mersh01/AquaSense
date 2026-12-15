package com.aquasense.telemetry.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "telemetry_ingestion_failures")
public class TelemetryIngestionFailureEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "device_id")
    private UUID deviceId;

    @Column(name = "external_device_id", nullable = false, length = 150)
    private String externalDeviceId;

    @Column(name = "message_id", length = 150)
    private String messageId;

    @Column(name = "failure_code", nullable = false, length = 50)
    private String failureCode;

    @Column(name = "failure_detail", nullable = false, length = 500)
    private String failureDetail;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (receivedAt == null) {
            receivedAt = Instant.now();
        }
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public void setDeviceId(UUID deviceId) {
        this.deviceId = deviceId;
    }

    public void setExternalDeviceId(String externalDeviceId) {
        this.externalDeviceId = externalDeviceId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public void setFailureCode(String failureCode) {
        this.failureCode = failureCode;
    }

    public void setFailureDetail(String failureDetail) {
        this.failureDetail = failureDetail;
    }

    public UUID getId() {
        return id;
    }

    public UUID getDeviceId() {
        return deviceId;
    }

    public String getExternalDeviceId() {
        return externalDeviceId;
    }

    public String getMessageId() {
        return messageId;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public String getFailureDetail() {
        return failureDetail;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}
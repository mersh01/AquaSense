package com.aquasense.telemetry.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "telemetry_ingestion_failures")
public class TelemetryIngestionFailureEntity {

    public static final String STATUS_QUARANTINED = "QUARANTINED";
    public static final String STATUS_REPLAYED = "REPLAYED";
    public static final String STATUS_DISCARDED = "DISCARDED";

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

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "quarantine_payload", columnDefinition = "jsonb")
    private Map<String, Object> quarantinePayload;

    @Column(name = "replay_status", nullable = false, length = 30)
    private String replayStatus = STATUS_QUARANTINED;

    @Column(name = "replayed_at")
    private Instant replayedAt;

    @Column(name = "replayed_by_user_id")
    private UUID replayedByUserId;

    @Column(name = "replay_reading_id")
    private UUID replayReadingId;

    @Column(name = "discarded_at")
    private Instant discardedAt;

    @Column(name = "discarded_by_user_id")
    private UUID discardedByUserId;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (receivedAt == null) {
            receivedAt = Instant.now();
        }
        if (replayStatus == null) {
            replayStatus = STATUS_QUARANTINED;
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

    public Map<String, Object> getQuarantinePayload() {
        return quarantinePayload;
    }

    public void setQuarantinePayload(Map<String, Object> quarantinePayload) {
        this.quarantinePayload = quarantinePayload;
    }

    public String getReplayStatus() {
        return replayStatus;
    }

    public void setReplayStatus(String replayStatus) {
        this.replayStatus = replayStatus;
    }

    public Instant getReplayedAt() {
        return replayedAt;
    }

    public void setReplayedAt(Instant replayedAt) {
        this.replayedAt = replayedAt;
    }

    public UUID getReplayedByUserId() {
        return replayedByUserId;
    }

    public void setReplayedByUserId(UUID replayedByUserId) {
        this.replayedByUserId = replayedByUserId;
    }

    public UUID getReplayReadingId() {
        return replayReadingId;
    }

    public void setReplayReadingId(UUID replayReadingId) {
        this.replayReadingId = replayReadingId;
    }

    public Instant getDiscardedAt() {
        return discardedAt;
    }

    public void setDiscardedAt(Instant discardedAt) {
        this.discardedAt = discardedAt;
    }

    public UUID getDiscardedByUserId() {
        return discardedByUserId;
    }

    public void setDiscardedByUserId(UUID discardedByUserId) {
        this.discardedByUserId = discardedByUserId;
    }
}
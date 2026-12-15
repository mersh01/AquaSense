package com.aquasense.telemetry.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "meter_readings")
public class MeterReadingEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "device_id", nullable = false)
    private UUID deviceId;

    @Column(name = "installation_id")
    private UUID installationId;

    @Column(name = "message_id", nullable = false, length = 150)
    private String messageId;

    @Column(name = "sequence_number")
    private Long sequenceNumber;

    @Column(name = "reading_value", nullable = false, precision = 20, scale = 6)
    private BigDecimal readingValue;

    @Column(name = "reading_unit", nullable = false, length = 20)
    private String readingUnit;

    @Column(name = "measured_at", nullable = false)
    private Instant measuredAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "validation_status", nullable = false, length = 30)
    private String validationStatus;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (receivedAt == null) {
            receivedAt = Instant.now();
        }
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public void setDeviceId(UUID deviceId) {
        this.deviceId = deviceId;
    }

    public void setInstallationId(UUID installationId) {
        this.installationId = installationId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public void setSequenceNumber(Long sequenceNumber) {
        this.sequenceNumber = sequenceNumber;
    }

    public void setReadingValue(BigDecimal readingValue) {
        this.readingValue = readingValue;
    }

    public void setReadingUnit(String readingUnit) {
        this.readingUnit = readingUnit;
    }

    public void setMeasuredAt(Instant measuredAt) {
        this.measuredAt = measuredAt;
    }

    public void setValidationStatus(String validationStatus) {
        this.validationStatus = validationStatus;
    }

    public UUID getDeviceId() {
        return deviceId;
    }

    public String getMessageId() {
        return messageId;
    }

    public BigDecimal getReadingValue() {
        return readingValue;
    }

    public String getReadingUnit() {
        return readingUnit;
    }

    public Instant getMeasuredAt() {
        return measuredAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public String getValidationStatus() {
        return validationStatus;
    }
}
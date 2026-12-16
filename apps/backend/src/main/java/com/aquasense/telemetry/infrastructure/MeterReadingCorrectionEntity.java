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
@Table(name = "meter_reading_corrections")
public class MeterReadingCorrectionEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "meter_reading_id", nullable = false)
    private UUID meterReadingId;

    @Column(name = "original_value", nullable = false, precision = 20, scale = 6)
    private BigDecimal originalValue;

    @Column(name = "corrected_value", nullable = false, precision = 20, scale = 6)
    private BigDecimal correctedValue;

    @Column(name = "original_unit", nullable = false, length = 20)
    private String originalUnit;

    @Column(name = "corrected_unit", nullable = false, length = 20)
    private String correctedUnit;

    @Column(nullable = false)
    private String reason;

    @Column(name = "actor_user_id", nullable = false)
    private UUID actorUserId;

    @Column(name = "calculation_version", nullable = false, length = 50)
    private String calculationVersion;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public UUID getMeterReadingId() { return meterReadingId; }
    public void setMeterReadingId(UUID meterReadingId) { this.meterReadingId = meterReadingId; }
    public BigDecimal getOriginalValue() { return originalValue; }
    public void setOriginalValue(BigDecimal originalValue) { this.originalValue = originalValue; }
    public BigDecimal getCorrectedValue() { return correctedValue; }
    public void setCorrectedValue(BigDecimal correctedValue) { this.correctedValue = correctedValue; }
    public String getOriginalUnit() { return originalUnit; }
    public void setOriginalUnit(String originalUnit) { this.originalUnit = originalUnit; }
    public String getCorrectedUnit() { return correctedUnit; }
    public void setCorrectedUnit(String correctedUnit) { this.correctedUnit = correctedUnit; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public UUID getActorUserId() { return actorUserId; }
    public void setActorUserId(UUID actorUserId) { this.actorUserId = actorUserId; }
    public String getCalculationVersion() { return calculationVersion; }
    public void setCalculationVersion(String calculationVersion) { this.calculationVersion = calculationVersion; }
    public Instant getCreatedAt() { return createdAt; }
}

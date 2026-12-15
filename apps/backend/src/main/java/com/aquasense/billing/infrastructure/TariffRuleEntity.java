package com.aquasense.billing.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "tariff_rules")
public class TariffRuleEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "tariff_plan_id", nullable = false)
    private UUID tariffPlanId;

    @Column(name = "minimum_usage", precision = 20, scale = 6)
    private BigDecimal minimumUsage;

    @Column(name = "maximum_usage", precision = 20, scale = 6)
    private BigDecimal maximumUsage;

    @Column(name = "unit_price", nullable = false, precision = 20, scale = 6)
    private BigDecimal unitPrice;

    @Column(name = "fixed_charge", nullable = false, precision = 20, scale = 6)
    private BigDecimal fixedCharge = BigDecimal.ZERO;

    @Column(name = "calculation_type", nullable = false, length = 50)
    private String calculationType = "LINEAR";

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public UUID getTariffPlanId() {
        return tariffPlanId;
    }

    public void setTariffPlanId(UUID tariffPlanId) {
        this.tariffPlanId = tariffPlanId;
    }

    public BigDecimal getMinimumUsage() {
        return minimumUsage;
    }

    public void setMinimumUsage(BigDecimal minimumUsage) {
        this.minimumUsage = minimumUsage;
    }

    public BigDecimal getMaximumUsage() {
        return maximumUsage;
    }

    public void setMaximumUsage(BigDecimal maximumUsage) {
        this.maximumUsage = maximumUsage;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(BigDecimal unitPrice) {
        this.unitPrice = unitPrice;
    }

    public BigDecimal getFixedCharge() {
        return fixedCharge;
    }

    public void setFixedCharge(BigDecimal fixedCharge) {
        this.fixedCharge = fixedCharge;
    }

    public String getCalculationType() {
        return calculationType;
    }

    public void setCalculationType(String calculationType) {
        this.calculationType = calculationType;
    }

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }
}
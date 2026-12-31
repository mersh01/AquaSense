package com.aquasense.inventory.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "stock_balances")
public class StockBalanceEntity {

    @EmbeddedId
    private StockBalanceId id;

    @Column(name = "quantity_on_hand", nullable = false, precision = 20, scale = 4)
    private BigDecimal quantityOnHand = BigDecimal.ZERO;

    @Column(name = "quantity_reserved", nullable = false, precision = 20, scale = 4)
    private BigDecimal quantityReserved = BigDecimal.ZERO;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Embeddable
    public static class StockBalanceId implements Serializable {

        @Column(name = "tenant_id", nullable = false)
        private UUID tenantId;

        @Column(name = "inventory_item_id", nullable = false)
        private UUID inventoryItemId;

        @Column(name = "stock_location_id", nullable = false)
        private UUID stockLocationId;

        public StockBalanceId() {}

        public StockBalanceId(UUID tenantId, UUID inventoryItemId, UUID stockLocationId) {
            this.tenantId = tenantId;
            this.inventoryItemId = inventoryItemId;
            this.stockLocationId = stockLocationId;
        }

        public UUID getTenantId() {
            return tenantId;
        }

        public void setTenantId(UUID tenantId) {
            this.tenantId = tenantId;
        }

        public UUID getInventoryItemId() {
            return inventoryItemId;
        }

        public void setInventoryItemId(UUID inventoryItemId) {
            this.inventoryItemId = inventoryItemId;
        }

        public UUID getStockLocationId() {
            return stockLocationId;
        }

        public void setStockLocationId(UUID stockLocationId) {
            this.stockLocationId = stockLocationId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (o == null || getClass() != o.getClass()) {
                return false;
            }
            StockBalanceId that = (StockBalanceId) o;
            return Objects.equals(tenantId, that.tenantId)
                    && Objects.equals(inventoryItemId, that.inventoryItemId)
                    && Objects.equals(stockLocationId, that.stockLocationId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(tenantId, inventoryItemId, stockLocationId);
        }
    }

    @PrePersist
    @PreUpdate
    void touchUpdatedAt() {
        updatedAt = Instant.now();
    }

    public StockBalanceId getId() {
        return id;
    }

    public void setId(StockBalanceId id) {
        this.id = id;
    }

    public BigDecimal getQuantityOnHand() {
        return quantityOnHand;
    }

    public void setQuantityOnHand(BigDecimal quantityOnHand) {
        this.quantityOnHand = quantityOnHand;
    }

    public BigDecimal getQuantityReserved() {
        return quantityReserved;
    }

    public void setQuantityReserved(BigDecimal quantityReserved) {
        this.quantityReserved = quantityReserved;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
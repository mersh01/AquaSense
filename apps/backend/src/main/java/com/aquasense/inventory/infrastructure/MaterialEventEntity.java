package com.aquasense.inventory.infrastructure;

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
@Table(name = "material_events")
public class MaterialEventEntity {

    public static final String TYPE_REQUEST_SUBMITTED = "MATERIAL_REQUEST_SUBMITTED";
    public static final String TYPE_REQUEST_APPROVED = "MATERIAL_REQUEST_APPROVED";
    public static final String TYPE_REQUEST_REJECTED = "MATERIAL_REQUEST_REJECTED";
    public static final String TYPE_REQUEST_CANCELLED = "MATERIAL_REQUEST_CANCELLED";
    public static final String TYPE_REQUEST_HANDED_OVER = "MATERIAL_REQUEST_HANDED_OVER";
    public static final String TYPE_REQUEST_RECEIVED = "MATERIAL_REQUEST_RECEIVED";
    public static final String TYPE_REQUEST_RETURNED = "MATERIAL_REQUEST_RETURNED";
    public static final String TYPE_MATERIAL_USED_ON_WORK_ORDER = "MATERIAL_USED_ON_WORK_ORDER";
    public static final String TYPE_CUSTODY_TRANSFER_SUBMITTED = "MATERIAL_CUSTODY_TRANSFER_SUBMITTED";
    public static final String TYPE_CUSTODY_TRANSFER_ACCEPTED = "MATERIAL_CUSTODY_TRANSFER_ACCEPTED";
    public static final String TYPE_CUSTODY_TRANSFER_REJECTED = "MATERIAL_CUSTODY_TRANSFER_REJECTED";
    public static final String TYPE_CUSTODY_TRANSFER_CANCELLED = "MATERIAL_CUSTODY_TRANSFER_CANCELLED";
    public static final String TYPE_CUSTODY_RETURNED = "MATERIAL_CUSTODY_RETURNED";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "actor_user_id", nullable = false)
    private UUID actorUserId;

    @Column(name = "material_request_id")
    private UUID materialRequestId;

    @Column(name = "inventory_item_id")
    private UUID inventoryItemId;

    @Column(name = "serial_unit_id")
    private UUID serialUnitId;

    @Column(name = "stock_location_id")
    private UUID stockLocationId;

    @Column(precision = 20, scale = 4)
    private BigDecimal quantity;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> details = Map.of();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = Instant.now();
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

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public void setActorUserId(UUID actorUserId) {
        this.actorUserId = actorUserId;
    }

    public UUID getMaterialRequestId() {
        return materialRequestId;
    }

    public void setMaterialRequestId(UUID materialRequestId) {
        this.materialRequestId = materialRequestId;
    }

    public UUID getInventoryItemId() {
        return inventoryItemId;
    }

    public void setInventoryItemId(UUID inventoryItemId) {
        this.inventoryItemId = inventoryItemId;
    }

    public UUID getSerialUnitId() {
        return serialUnitId;
    }

    public void setSerialUnitId(UUID serialUnitId) {
        this.serialUnitId = serialUnitId;
    }

    public UUID getStockLocationId() {
        return stockLocationId;
    }

    public void setStockLocationId(UUID stockLocationId) {
        this.stockLocationId = stockLocationId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    public void setDetails(Map<String, Object> details) {
        this.details = details == null ? Map.of() : details;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
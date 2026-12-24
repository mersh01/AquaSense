package com.aquasense.inventory.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_materials")
public class CustomerMaterialEntity {

    public static final String SOURCE_FIELD_METER = "FIELD_METER_INSTALL";
    public static final String SOURCE_WORK_ORDER_PART = "WORK_ORDER_PART";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "service_connection_id", nullable = false)
    private UUID serviceConnectionId;

    @Column(name = "inventory_item_id", nullable = false)
    private UUID inventoryItemId;

    @Column(name = "serial_unit_id")
    private UUID serialUnitId;

    @Column(name = "device_id")
    private UUID deviceId;

    @Column(nullable = false, precision = 20, scale = 4)
    private BigDecimal quantity;

    @Column(name = "work_order_id", nullable = false)
    private UUID workOrderId;

    @Column(name = "stock_movement_id")
    private UUID stockMovementId;

    @Column(name = "field_review_id")
    private UUID fieldReviewId;

    @Column(name = "registration_source", nullable = false, length = 40)
    private String registrationSource;

    @Column(name = "registered_at", nullable = false)
    private Instant registeredAt;

    @Column(name = "registered_by_user_id", nullable = false)
    private UUID registeredByUserId;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (registeredAt == null) {
            registeredAt = Instant.now();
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

    public UUID getCustomerId() {
        return customerId;
    }

    public void setCustomerId(UUID customerId) {
        this.customerId = customerId;
    }

    public UUID getServiceConnectionId() {
        return serviceConnectionId;
    }

    public void setServiceConnectionId(UUID serviceConnectionId) {
        this.serviceConnectionId = serviceConnectionId;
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

    public UUID getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(UUID deviceId) {
        this.deviceId = deviceId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public UUID getWorkOrderId() {
        return workOrderId;
    }

    public void setWorkOrderId(UUID workOrderId) {
        this.workOrderId = workOrderId;
    }

    public UUID getStockMovementId() {
        return stockMovementId;
    }

    public void setStockMovementId(UUID stockMovementId) {
        this.stockMovementId = stockMovementId;
    }

    public UUID getFieldReviewId() {
        return fieldReviewId;
    }

    public void setFieldReviewId(UUID fieldReviewId) {
        this.fieldReviewId = fieldReviewId;
    }

    public String getRegistrationSource() {
        return registrationSource;
    }

    public void setRegistrationSource(String registrationSource) {
        this.registrationSource = registrationSource;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }

    public UUID getRegisteredByUserId() {
        return registeredByUserId;
    }

    public void setRegisteredByUserId(UUID registeredByUserId) {
        this.registeredByUserId = registeredByUserId;
    }
}
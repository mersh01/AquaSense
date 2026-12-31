package com.aquasense.inventory.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "material_request_lines")
public class MaterialRequestLineEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "material_request_id", nullable = false)
    private UUID materialRequestId;

    @Column(name = "inventory_item_id", nullable = false)
    private UUID inventoryItemId;

    @Column(name = "serial_unit_id")
    private UUID serialUnitId;

    @Column(name = "requested_quantity", nullable = false, precision = 20, scale = 4)
    private BigDecimal requestedQuantity;

    @Column(name = "approved_quantity", precision = 20, scale = 4)
    private BigDecimal approvedQuantity;

    @Column(name = "handed_over_quantity", nullable = false, precision = 20, scale = 4)
    private BigDecimal handedOverQuantity = BigDecimal.ZERO;

    @Column(name = "received_quantity", nullable = false, precision = 20, scale = 4)
    private BigDecimal receivedQuantity = BigDecimal.ZERO;

    @Column(name = "returned_quantity", nullable = false, precision = 20, scale = 4)
    private BigDecimal returnedQuantity = BigDecimal.ZERO;

    @Column(name = "used_quantity", nullable = false, precision = 20, scale = 4)
    private BigDecimal usedQuantity = BigDecimal.ZERO;

    @Column(name = "transferred_quantity", nullable = false, precision = 20, scale = 4)
    private BigDecimal transferredQuantity = BigDecimal.ZERO;

    @Column(name = "current_holder_user_id")
    private UUID currentHolderUserId;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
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

    public BigDecimal getRequestedQuantity() {
        return requestedQuantity;
    }

    public void setRequestedQuantity(BigDecimal requestedQuantity) {
        this.requestedQuantity = requestedQuantity;
    }

    public BigDecimal getApprovedQuantity() {
        return approvedQuantity;
    }

    public void setApprovedQuantity(BigDecimal approvedQuantity) {
        this.approvedQuantity = approvedQuantity;
    }

    public BigDecimal getHandedOverQuantity() {
        return handedOverQuantity;
    }

    public void setHandedOverQuantity(BigDecimal handedOverQuantity) {
        this.handedOverQuantity = handedOverQuantity;
    }

    public BigDecimal getReceivedQuantity() {
        return receivedQuantity;
    }

    public void setReceivedQuantity(BigDecimal receivedQuantity) {
        this.receivedQuantity = receivedQuantity;
    }

    public BigDecimal getReturnedQuantity() {
        return returnedQuantity;
    }

    public void setReturnedQuantity(BigDecimal returnedQuantity) {
        this.returnedQuantity = returnedQuantity;
    }

    public BigDecimal getUsedQuantity() {
        return usedQuantity;
    }

    public void setUsedQuantity(BigDecimal usedQuantity) {
        this.usedQuantity = usedQuantity;
    }

    public BigDecimal getTransferredQuantity() {
        return transferredQuantity;
    }

    public void setTransferredQuantity(BigDecimal transferredQuantity) {
        this.transferredQuantity = transferredQuantity;
    }

    public UUID getCurrentHolderUserId() {
        return currentHolderUserId;
    }

    public void setCurrentHolderUserId(UUID currentHolderUserId) {
        this.currentHolderUserId = currentHolderUserId;
    }

    public BigDecimal quantityAvailableToUse() {
        return receivedQuantity.subtract(returnedQuantity).subtract(usedQuantity).subtract(transferredQuantity);
    }
}
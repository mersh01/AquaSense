package com.aquasense.inventory.api;

import java.math.BigDecimal;
import java.util.UUID;

/** Issues quantity-tracked stock from maintenance or other modules (modulith-safe). */
public interface InventoryStockIssueApi {

    record StockIssueResult(UUID stockMovementId) {}

    StockIssueResult issueQuantity(
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantity,
            String referenceNumber,
            String notes);

    /** Issues quantity-tracked stock from a user custody location onto a work order. */
    StockIssueResult issueFromCustody(
            UUID holderUserId,
            UUID inventoryItemId,
            UUID custodyStockLocationId,
            BigDecimal quantity,
            UUID workOrderId,
            String referenceNumber,
            String notes);

    /**
     * Issues quantity-tracked stock onto a work order from the assigned technician's
     * custody holding. Warehouse locations are rejected.
     */
    StockIssueResult issueForWorkOrder(
            UUID workOrderId,
            UUID assignedTechnicianUserId,
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantity,
            String referenceNumber,
            String notes);
}
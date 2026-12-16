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
}
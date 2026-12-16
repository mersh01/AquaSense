package com.aquasense.inventory.application;

import com.aquasense.inventory.api.InventoryStockIssueApi;
import com.aquasense.inventory.infrastructure.StockMovementEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class InventoryStockIssueApiImpl implements InventoryStockIssueApi {

    private final StockMovementService stockMovementService;

    public InventoryStockIssueApiImpl(StockMovementService stockMovementService) {
        this.stockMovementService = stockMovementService;
    }

    @Override
    @Transactional
    public StockIssueResult issueQuantity(
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantity,
            String referenceNumber,
            String notes) {
        StockMovementEntity movement = stockMovementService.recordIssue(
                inventoryItemId, stockLocationId, quantity, referenceNumber, notes);
        return new StockIssueResult(movement.getId());
    }
}
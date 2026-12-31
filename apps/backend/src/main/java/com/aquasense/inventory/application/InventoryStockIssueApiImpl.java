package com.aquasense.inventory.application;

import com.aquasense.inventory.api.InventoryStockIssueApi;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockLocationRepository;
import com.aquasense.inventory.infrastructure.StockMovementEntity;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class InventoryStockIssueApiImpl implements InventoryStockIssueApi {

    private final StockMovementService stockMovementService;
    private final CustodyMaterialUseService custodyMaterialUseService;
    private final StockLocationRepository stockLocationRepository;

    public InventoryStockIssueApiImpl(
            StockMovementService stockMovementService,
            CustodyMaterialUseService custodyMaterialUseService,
            StockLocationRepository stockLocationRepository) {
        this.stockMovementService = stockMovementService;
        this.custodyMaterialUseService = custodyMaterialUseService;
        this.stockLocationRepository = stockLocationRepository;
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

    @Override
    @Transactional
    public StockIssueResult issueFromCustody(
            UUID holderUserId,
            UUID inventoryItemId,
            UUID custodyStockLocationId,
            BigDecimal quantity,
            UUID workOrderId,
            String referenceNumber,
            String notes) {
        StockMovementEntity movement = custodyMaterialUseService.issueQuantityFromCustody(
                holderUserId,
                inventoryItemId,
                custodyStockLocationId,
                quantity,
                workOrderId,
                referenceNumber,
                notes);
        return new StockIssueResult(movement.getId());
    }

    @Override
    @Transactional
    public StockIssueResult issueForWorkOrder(
            UUID workOrderId,
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantity,
            String referenceNumber,
            String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        StockLocationEntity location = stockLocationRepository
                .findByTenantIdAndId(tenantId, stockLocationId)
                .orElseThrow(() -> new StockLocationNotFoundException(stockLocationId));
        if (StockLocationEntity.TYPE_CUSTODY.equals(location.getLocationType())) {
            UUID holderUserId = location.getHolderUserId();
            if (holderUserId == null) {
                throw new IllegalStateException("Custody location is missing a holder");
            }
            return issueFromCustody(
                    holderUserId, inventoryItemId, stockLocationId, quantity, workOrderId, referenceNumber, notes);
        }
        return issueQuantity(inventoryItemId, stockLocationId, quantity, referenceNumber, notes);
    }
}
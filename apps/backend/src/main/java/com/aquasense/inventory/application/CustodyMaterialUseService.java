package com.aquasense.inventory.application;

import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.inventory.infrastructure.MaterialEventEntity;
import com.aquasense.inventory.infrastructure.MaterialEventRepository;
import com.aquasense.inventory.infrastructure.MaterialRequestLineEntity;
import com.aquasense.inventory.infrastructure.MaterialRequestLineRepository;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockLocationRepository;
import com.aquasense.inventory.infrastructure.StockMovementEntity;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Service
public class CustodyMaterialUseService {

    private final StockLocationRepository stockLocationRepository;
    private final StockMovementService stockMovementService;
    private final MaterialRequestLineRepository materialRequestLineRepository;
    private final MaterialEventRepository materialEventRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final InventoryAccessContext inventoryAccessContext;

    public CustodyMaterialUseService(
            StockLocationRepository stockLocationRepository,
            StockMovementService stockMovementService,
            MaterialRequestLineRepository materialRequestLineRepository,
            MaterialEventRepository materialEventRepository,
            InventoryItemRepository inventoryItemRepository,
            InventoryAccessContext inventoryAccessContext) {
        this.stockLocationRepository = stockLocationRepository;
        this.stockMovementService = stockMovementService;
        this.materialRequestLineRepository = materialRequestLineRepository;
        this.materialEventRepository = materialEventRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.inventoryAccessContext = inventoryAccessContext;
    }

    @Transactional
    public StockMovementEntity issueQuantityFromCustody(
            UUID holderUserId,
            UUID inventoryItemId,
            UUID custodyStockLocationId,
            BigDecimal quantity,
            UUID workOrderId,
            String referenceNumber,
            String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        assertHolderAccess(tenantId, holderUserId);
        StockLocationEntity location = resolveCustodyLocation(tenantId, holderUserId, custodyStockLocationId);
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, inventoryItemId)
                .orElseThrow(() -> new InventoryItemNotFoundException(inventoryItemId));
        if (item.isTracksSerial()) {
            throw new SerializedItemQuantityMovementException(inventoryItemId);
        }
        StockMovementEntity movement = stockMovementService.recordCustodyIssue(
                inventoryItemId, location.getId(), quantity, workOrderId, referenceNumber, notes);
        allocateUseToMaterialLines(tenantId, holderUserId, inventoryItemId, quantity);
        recordUseEvent(tenantId, holderUserId, inventoryItemId, location.getId(), quantity, workOrderId, null);
        return movement;
    }

    @Transactional
    public StockMovementEntity issueQuantityFromCustodyOnBehalf(
            UUID holderUserId,
            UUID inventoryItemId,
            UUID custodyStockLocationId,
            BigDecimal quantity,
            UUID workOrderId,
            String referenceNumber,
            String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        StockLocationEntity location = resolveCustodyLocation(tenantId, holderUserId, custodyStockLocationId);
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, inventoryItemId)
                .orElseThrow(() -> new InventoryItemNotFoundException(inventoryItemId));
        if (item.isTracksSerial()) {
            throw new SerializedItemQuantityMovementException(inventoryItemId);
        }
        StockMovementEntity movement = stockMovementService.recordCustodyIssue(
                inventoryItemId, location.getId(), quantity, workOrderId, referenceNumber, notes);
        allocateUseToMaterialLines(tenantId, holderUserId, inventoryItemId, quantity);
        recordUseEvent(tenantId, holderUserId, inventoryItemId, location.getId(), quantity, workOrderId, null);
        return movement;
    }

    @Transactional
    public StockMovementEntity issueSerialFromCustody(
            UUID holderUserId,
            UUID unitInventoryItemId,
            UUID custodyStockLocationId,
            UUID serialUnitId,
            UUID workOrderId,
            String referenceNumber,
            String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        assertHolderAccess(tenantId, holderUserId);
        return issueSerialFromCustodyInternal(
                tenantId, holderUserId, unitInventoryItemId, custodyStockLocationId, serialUnitId, workOrderId,
                referenceNumber, notes);
    }

    @Transactional
    public StockMovementEntity issueSerialFromCustodyOnBehalf(
            UUID holderUserId,
            UUID unitInventoryItemId,
            UUID custodyStockLocationId,
            UUID serialUnitId,
            UUID workOrderId,
            String referenceNumber,
            String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        return issueSerialFromCustodyInternal(
                tenantId, holderUserId, unitInventoryItemId, custodyStockLocationId, serialUnitId, workOrderId,
                referenceNumber, notes);
    }

    private StockMovementEntity issueSerialFromCustodyInternal(
            UUID tenantId,
            UUID holderUserId,
            UUID unitInventoryItemId,
            UUID custodyStockLocationId,
            UUID serialUnitId,
            UUID workOrderId,
            String referenceNumber,
            String notes) {
        StockLocationEntity location = resolveCustodyLocation(tenantId, holderUserId, custodyStockLocationId);
        StockMovementEntity movement = stockMovementService.recordSerialCustodyIssue(
                unitInventoryItemId, location.getId(), workOrderId, referenceNumber, notes);
        allocateUseToMaterialLines(tenantId, holderUserId, unitInventoryItemId, BigDecimal.ONE);
        recordUseEvent(
                tenantId, holderUserId, unitInventoryItemId, location.getId(), BigDecimal.ONE, workOrderId, serialUnitId);
        return movement;
    }

    private void allocateUseToMaterialLines(UUID tenantId, UUID holderUserId, UUID inventoryItemId, BigDecimal quantity) {
        BigDecimal remaining = quantity;
        var lines = materialRequestLineRepository.findOpenHoldingLines(tenantId, holderUserId, inventoryItemId);
        for (MaterialRequestLineEntity line : lines) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal available = line.quantityAvailableToUse();
            if (available.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal applied = available.min(remaining);
            line.setUsedQuantity(line.getUsedQuantity().add(applied));
            materialRequestLineRepository.save(line);
            remaining = remaining.subtract(applied);
        }
    }

    private StockLocationEntity resolveCustodyLocation(UUID tenantId, UUID holderUserId, UUID custodyStockLocationId) {
        StockLocationEntity location = stockLocationRepository
                .findByTenantIdAndId(tenantId, custodyStockLocationId)
                .orElseThrow(() -> new StockLocationNotFoundException(custodyStockLocationId));
        if (!StockLocationEntity.TYPE_CUSTODY.equals(location.getLocationType())) {
            throw new InvalidMaterialRequestStateException("Stock location is not a custody holding");
        }
        if (!holderUserId.equals(location.getHolderUserId())) {
            throw new MaterialRequestSeparationOfDutiesException("Custody location does not belong to the holder");
        }
        return location;
    }

    private void assertHolderAccess(UUID tenantId, UUID holderUserId) {
        UUID actorUserId = inventoryAccessContext.requireUserId(tenantId);
        if (!holderUserId.equals(actorUserId)) {
            throw new MaterialRequestSeparationOfDutiesException("Only the custody holder can consume held material");
        }
    }

    private void recordUseEvent(
            UUID tenantId,
            UUID holderUserId,
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantity,
            UUID workOrderId,
            UUID serialUnitId) {
        MaterialEventEntity event = new MaterialEventEntity();
        event.setTenantId(tenantId);
        event.setEventType(MaterialEventEntity.TYPE_MATERIAL_USED_ON_WORK_ORDER);
        event.setActorUserId(holderUserId);
        event.setInventoryItemId(inventoryItemId);
        event.setSerialUnitId(serialUnitId);
        event.setStockLocationId(stockLocationId);
        event.setQuantity(quantity);
        event.setDetails(Map.of("workOrderId", workOrderId.toString()));
        materialEventRepository.save(event);
    }
}
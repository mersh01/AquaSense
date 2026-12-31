package com.aquasense.inventory.application;

import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.inventory.infrastructure.InventorySerialUnitEntity;
import com.aquasense.inventory.infrastructure.InventorySerialUnitRepository;
import com.aquasense.inventory.infrastructure.MaterialEventEntity;
import com.aquasense.inventory.infrastructure.MaterialEventRepository;
import com.aquasense.inventory.infrastructure.MaterialRequestLineEntity;
import com.aquasense.inventory.infrastructure.MaterialRequestLineRepository;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockLocationRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Service
public class MaterialHoldingsReturnService {

    public record ReturnHolding(UUID warehouseLocationId, UUID inventoryItemId, UUID serialUnitId, BigDecimal quantity) {}

    private final InventoryAccessContext inventoryAccessContext;
    private final StockLocationRepository stockLocationRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final InventorySerialUnitRepository serialUnitRepository;
    private final MaterialRequestLineRepository materialRequestLineRepository;
    private final StockMovementService stockMovementService;
    private final MaterialEventRepository materialEventRepository;
    private final MaterialHoldingsService materialHoldingsService;

    public MaterialHoldingsReturnService(
            InventoryAccessContext inventoryAccessContext,
            StockLocationRepository stockLocationRepository,
            InventoryItemRepository inventoryItemRepository,
            InventorySerialUnitRepository serialUnitRepository,
            MaterialRequestLineRepository materialRequestLineRepository,
            StockMovementService stockMovementService,
            MaterialEventRepository materialEventRepository,
            MaterialHoldingsService materialHoldingsService) {
        this.inventoryAccessContext = inventoryAccessContext;
        this.stockLocationRepository = stockLocationRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.serialUnitRepository = serialUnitRepository;
        this.materialRequestLineRepository = materialRequestLineRepository;
        this.stockMovementService = stockMovementService;
        this.materialEventRepository = materialEventRepository;
        this.materialHoldingsService = materialHoldingsService;
    }

    @Transactional
    public MaterialHoldingsService.HoldingsView returnToStore(ReturnHolding command) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID holderUserId = inventoryAccessContext.requireUserId(tenantId);
        if (command == null || command.warehouseLocationId() == null || command.inventoryItemId() == null) {
            throw new InvalidMaterialRequestLineException("Warehouse and item are required to return holdings");
        }
        StockLocationEntity custody = stockLocationRepository
                .findByTenantIdAndLocationTypeAndHolderUserId(tenantId, StockLocationEntity.TYPE_CUSTODY, holderUserId)
                .orElseThrow(() -> new InvalidMaterialRequestStateException("You have no material in custody to return"));
        StockLocationEntity warehouse = stockLocationRepository
                .findByTenantIdAndId(tenantId, command.warehouseLocationId())
                .orElseThrow(() -> new StockLocationNotFoundException(command.warehouseLocationId()));
        if (!StockLocationEntity.TYPE_WAREHOUSE.equals(warehouse.getLocationType())
                || !StockLocationEntity.STATUS_ACTIVE.equals(warehouse.getStatus())) {
            throw new InvalidMaterialRequestLineException("Return destination must be an active store location");
        }
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, command.inventoryItemId())
                .orElseThrow(() -> new InventoryItemNotFoundException(command.inventoryItemId()));
        String reference = "CUSTODY-RET-" + holderUserId;
        if (item.isTracksSerial()) {
            returnSerial(tenantId, holderUserId, custody, warehouse, item, command, reference);
        } else {
            returnQuantity(tenantId, holderUserId, custody, warehouse, item, command, reference);
        }
        return materialHoldingsService.listForHolder(null);
    }

    private void returnQuantity(
            UUID tenantId,
            UUID holderUserId,
            StockLocationEntity custody,
            StockLocationEntity warehouse,
            InventoryItemEntity item,
            ReturnHolding command,
            String reference) {
        if (command.serialUnitId() != null) {
            throw new InvalidMaterialRequestLineException("Quantity item returns cannot include serialUnitId");
        }
        if (command.quantity() == null || command.quantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidMaterialRequestLineException("Returned quantity must be positive");
        }
        stockMovementService.returnMaterialFromCustody(
                item.getId(),
                custody.getId(),
                warehouse.getId(),
                command.quantity(),
                null,
                holderUserId,
                reference,
                "Custody holdings return");
        allocateQuantityReturn(tenantId, holderUserId, item.getId(), command.quantity());
        recordEvent(tenantId, holderUserId, item.getId(), null, warehouse.getId(), command.quantity());
    }

    private void returnSerial(
            UUID tenantId,
            UUID holderUserId,
            StockLocationEntity custody,
            StockLocationEntity warehouse,
            InventoryItemEntity item,
            ReturnHolding command,
            String reference) {
        if (command.serialUnitId() == null
                || command.quantity() == null
                || command.quantity().compareTo(BigDecimal.ONE) != 0) {
            throw new InvalidMaterialRequestLineException("Serial returns require serialUnitId and quantity 1");
        }
        InventorySerialUnitEntity unit = serialUnitRepository
                .findForUpdate(tenantId, command.serialUnitId())
                .orElseThrow(() -> new InventorySerialUnitNotFoundException(command.serialUnitId()));
        if (!unit.getInventoryItemId().equals(item.getId())
                || !InventorySerialUnitEntity.STATUS_IN_STOCK.equals(unit.getStatus())
                || !custody.getId().equals(unit.getStockLocationId())) {
            throw new InvalidMaterialRequestLineException("Serial unit is not available in your custody");
        }
        stockMovementService.returnSerialMaterialFromCustody(
                item.getId(),
                custody.getId(),
                warehouse.getId(),
                null,
                holderUserId,
                reference,
                "Custody holdings return");
        unit.setStockLocationId(warehouse.getId());
        unit.setStatus(InventorySerialUnitEntity.STATUS_IN_STOCK);
        serialUnitRepository.save(unit);
        for (MaterialRequestLineEntity line :
                materialRequestLineRepository.findOpenSerialHoldingLines(tenantId, holderUserId, unit.getId())) {
            line.setReturnedQuantity(line.getReturnedQuantity().add(BigDecimal.ONE));
            materialRequestLineRepository.save(line);
        }
        recordEvent(tenantId, holderUserId, item.getId(), unit.getId(), warehouse.getId(), BigDecimal.ONE);
    }

    private void allocateQuantityReturn(UUID tenantId, UUID holderUserId, UUID inventoryItemId, BigDecimal quantity) {
        BigDecimal remaining = quantity;
        for (MaterialRequestLineEntity line :
                materialRequestLineRepository.findOpenHoldingLines(tenantId, holderUserId, inventoryItemId)) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal available = line.quantityAvailableToUse();
            if (available.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal applied = available.min(remaining);
            line.setReturnedQuantity(line.getReturnedQuantity().add(applied));
            materialRequestLineRepository.save(line);
            remaining = remaining.subtract(applied);
        }
    }

    private void recordEvent(
            UUID tenantId, UUID actorUserId, UUID itemId, UUID serialUnitId, UUID warehouseId, BigDecimal quantity) {
        MaterialEventEntity event = new MaterialEventEntity();
        event.setTenantId(tenantId);
        event.setEventType(MaterialEventEntity.TYPE_CUSTODY_RETURNED);
        event.setActorUserId(actorUserId);
        event.setInventoryItemId(itemId);
        event.setSerialUnitId(serialUnitId);
        event.setStockLocationId(warehouseId);
        event.setQuantity(quantity);
        event.setDetails(Map.of());
        materialEventRepository.save(event);
    }
}

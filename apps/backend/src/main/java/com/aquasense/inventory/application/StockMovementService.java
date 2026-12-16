package com.aquasense.inventory.application;

import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.inventory.infrastructure.StockBalanceEntity;
import com.aquasense.inventory.infrastructure.StockBalanceRepository;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockMovementEntity;
import com.aquasense.inventory.infrastructure.StockMovementRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class StockMovementService {

    private final StockMovementRepository stockMovementRepository;
    private final StockBalanceRepository stockBalanceRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final StockLocationManagementService stockLocationManagementService;
    private final InventoryAccessContext inventoryAccessContext;

    public StockMovementService(
            StockMovementRepository stockMovementRepository,
            StockBalanceRepository stockBalanceRepository,
            InventoryItemRepository inventoryItemRepository,
            StockLocationManagementService stockLocationManagementService,
            InventoryAccessContext inventoryAccessContext) {
        this.stockMovementRepository = stockMovementRepository;
        this.stockBalanceRepository = stockBalanceRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.stockLocationManagementService = stockLocationManagementService;
        this.inventoryAccessContext = inventoryAccessContext;
    }

    @Transactional(readOnly = true)
    public Page<StockMovementEntity> listMovements(
            UUID inventoryItemId, UUID stockLocationId, String movementType, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return stockMovementRepository.search(tenantId, inventoryItemId, stockLocationId, movementType, pageable);
    }

    @Transactional(readOnly = true)
    public Page<StockBalanceEntity> listBalances(UUID inventoryItemId, UUID stockLocationId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return stockBalanceRepository.search(tenantId, inventoryItemId, stockLocationId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<StockBalanceEntity> listLowStock(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return stockBalanceRepository.findLowStock(tenantId, pageable);
    }

    @Transactional
    public StockMovementEntity recordReceipt(
            UUID inventoryItemId, UUID stockLocationId, BigDecimal quantity, String referenceNumber, String notes) {
        validateQuantity(quantity);
        InventoryItemEntity item = requireActiveQuantityItem(inventoryItemId);
        requireActiveManageableLocation(stockLocationId);
        increaseBalance(item.getId(), stockLocationId, quantity);
        return saveMovement(
                item.getId(),
                stockLocationId,
                StockMovementEntity.TYPE_RECEIPT,
                quantity,
                referenceNumber,
                notes,
                null);
    }

    @Transactional
    public StockMovementEntity recordSerialUnitReceipt(
            UUID inventoryItemId, UUID stockLocationId, String referenceNumber, String notes) {
        InventoryItemEntity item = requireActiveSerialItem(inventoryItemId);
        requireActiveManageableLocation(stockLocationId);
        increaseBalance(item.getId(), stockLocationId, BigDecimal.ONE);
        return saveMovement(
                item.getId(),
                stockLocationId,
                StockMovementEntity.TYPE_RECEIPT,
                BigDecimal.ONE,
                referenceNumber,
                notes,
                null);
    }

    @Transactional
    public StockMovementEntity recordSerialUnitIssue(
            UUID inventoryItemId, UUID stockLocationId, String referenceNumber, String notes) {
        InventoryItemEntity item = requireActiveSerialItem(inventoryItemId);
        requireActiveManageableLocation(stockLocationId);
        decreaseBalance(item.getId(), stockLocationId, BigDecimal.ONE);
        return saveMovement(
                item.getId(),
                stockLocationId,
                StockMovementEntity.TYPE_ISSUE,
                BigDecimal.ONE,
                referenceNumber,
                notes,
                null);
    }

    @Transactional
    public StockMovementEntity recordIssue(
            UUID inventoryItemId, UUID stockLocationId, BigDecimal quantity, String referenceNumber, String notes) {
        validateQuantity(quantity);
        InventoryItemEntity item = requireActiveQuantityItem(inventoryItemId);
        requireActiveManageableLocation(stockLocationId);
        decreaseBalance(item.getId(), stockLocationId, quantity);
        return saveMovement(
                item.getId(),
                stockLocationId,
                StockMovementEntity.TYPE_ISSUE,
                quantity,
                referenceNumber,
                notes,
                null);
    }

    @Transactional
    public TransferMovements recordTransfer(
            UUID inventoryItemId,
            UUID fromLocationId,
            UUID toLocationId,
            BigDecimal quantity,
            String referenceNumber,
            String notes) {
        validateQuantity(quantity);
        if (fromLocationId.equals(toLocationId)) {
            throw new IllegalArgumentException("Transfer source and destination must differ");
        }
        InventoryItemEntity item = requireActiveQuantityItem(inventoryItemId);
        requireActiveManageableLocation(fromLocationId);
        requireActiveManageableLocation(toLocationId);
        decreaseBalance(item.getId(), fromLocationId, quantity);
        StockMovementEntity outMovement = saveMovement(
                item.getId(),
                fromLocationId,
                StockMovementEntity.TYPE_TRANSFER_OUT,
                quantity,
                referenceNumber,
                notes,
                null);
        increaseBalance(item.getId(), toLocationId, quantity);
        StockMovementEntity inMovement = saveMovement(
                item.getId(),
                toLocationId,
                StockMovementEntity.TYPE_TRANSFER_IN,
                quantity,
                referenceNumber,
                notes,
                outMovement.getId());
        outMovement.setRelatedMovementId(inMovement.getId());
        stockMovementRepository.save(outMovement);
        return new TransferMovements(outMovement, inMovement);
    }

    @Transactional
    public StockMovementEntity recordAdjustment(
            UUID inventoryItemId,
            UUID stockLocationId,
            BigDecimal quantity,
            boolean increase,
            String referenceNumber,
            String notes) {
        validateQuantity(quantity);
        InventoryItemEntity item = requireActiveQuantityItem(inventoryItemId);
        requireActiveManageableLocation(stockLocationId);
        if (increase) {
            increaseBalance(item.getId(), stockLocationId, quantity);
        } else {
            decreaseBalance(item.getId(), stockLocationId, quantity);
        }
        return saveMovement(
                item.getId(),
                stockLocationId,
                StockMovementEntity.TYPE_ADJUSTMENT,
                quantity,
                referenceNumber,
                notes,
                null);
    }

    private void increaseBalance(UUID itemId, UUID locationId, BigDecimal quantity) {
        UUID tenantId = TenantContext.requireTenantId();
        StockBalanceEntity balance = stockBalanceRepository
                .findForUpdate(tenantId, itemId, locationId)
                .orElseGet(() -> newBalance(tenantId, itemId, locationId));
        balance.setQuantityOnHand(balance.getQuantityOnHand().add(quantity));
        stockBalanceRepository.save(balance);
    }

    private void decreaseBalance(UUID itemId, UUID locationId, BigDecimal quantity) {
        UUID tenantId = TenantContext.requireTenantId();
        StockBalanceEntity balance = stockBalanceRepository
                .findForUpdate(tenantId, itemId, locationId)
                .orElseGet(() -> newBalance(tenantId, itemId, locationId));
        BigDecimal available = balance.getQuantityOnHand();
        if (available.compareTo(quantity) < 0) {
            throw new InsufficientStockException(itemId, locationId, quantity, available);
        }
        balance.setQuantityOnHand(available.subtract(quantity));
        stockBalanceRepository.save(balance);
    }

    private StockMovementEntity saveMovement(
            UUID itemId,
            UUID locationId,
            String movementType,
            BigDecimal quantity,
            String referenceNumber,
            String notes,
            UUID relatedMovementId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID performedBy = inventoryAccessContext.requireUserId(tenantId);
        StockMovementEntity movement = new StockMovementEntity();
        movement.setTenantId(tenantId);
        movement.setInventoryItemId(itemId);
        movement.setStockLocationId(locationId);
        movement.setMovementType(movementType);
        movement.setQuantity(quantity);
        movement.setReferenceNumber(referenceNumber);
        movement.setPerformedBy(performedBy);
        movement.setRelatedMovementId(relatedMovementId);
        movement.setNotes(notes);
        return stockMovementRepository.save(movement);
    }

    private static StockBalanceEntity newBalance(UUID tenantId, UUID itemId, UUID locationId) {
        StockBalanceEntity balance = new StockBalanceEntity();
        balance.setId(new StockBalanceEntity.StockBalanceId(tenantId, itemId, locationId));
        balance.setQuantityOnHand(BigDecimal.ZERO);
        return balance;
    }

    private InventoryItemEntity requireActiveSerialItem(UUID itemId) {
        UUID tenantId = TenantContext.requireTenantId();
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, itemId)
                .orElseThrow(() -> new InventoryItemNotFoundException(itemId));
        if (!InventoryItemEntity.STATUS_ACTIVE.equals(item.getStatus())) {
            throw new InactiveInventoryResourceException("Inventory item is not active: " + itemId);
        }
        if (!item.isTracksSerial()) {
            throw new NonSerialInventoryItemException(itemId);
        }
        return item;
    }

    private InventoryItemEntity requireActiveQuantityItem(UUID itemId) {
        UUID tenantId = TenantContext.requireTenantId();
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, itemId)
                .orElseThrow(() -> new InventoryItemNotFoundException(itemId));
        if (!InventoryItemEntity.STATUS_ACTIVE.equals(item.getStatus())) {
            throw new InactiveInventoryResourceException("Inventory item is not active: " + itemId);
        }
        if (item.isTracksSerial()) {
            throw new SerializedItemQuantityMovementException(itemId);
        }
        return item;
    }

    private StockLocationEntity requireActiveManageableLocation(UUID locationId) {
        StockLocationEntity location = stockLocationManagementService.get(locationId);
        if (!StockLocationEntity.STATUS_ACTIVE.equals(location.getStatus())) {
            throw new InactiveInventoryResourceException("Stock location is not active: " + locationId);
        }
        stockLocationManagementService.assertManageAccess(locationId);
        return location;
    }

    private static void validateQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
    }

    public record TransferMovements(StockMovementEntity transferOut, StockMovementEntity transferIn) {}
}
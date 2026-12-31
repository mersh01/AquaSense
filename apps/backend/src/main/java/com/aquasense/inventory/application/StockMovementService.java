package com.aquasense.inventory.application;

import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.inventory.infrastructure.StockBalanceEntity;
import com.aquasense.inventory.infrastructure.StockBalanceRepository;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.inventory.infrastructure.StockLocationRepository;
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
    private final StockLocationRepository stockLocationRepository;
    private final InventoryAccessContext inventoryAccessContext;

    public StockMovementService(
            StockMovementRepository stockMovementRepository,
            StockBalanceRepository stockBalanceRepository,
            InventoryItemRepository inventoryItemRepository,
            StockLocationManagementService stockLocationManagementService,
            StockLocationRepository stockLocationRepository,
            InventoryAccessContext inventoryAccessContext) {
        this.stockMovementRepository = stockMovementRepository;
        this.stockBalanceRepository = stockBalanceRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.stockLocationManagementService = stockLocationManagementService;
        this.stockLocationRepository = stockLocationRepository;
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
        StockLocationEntity location = requireActiveManageableLocation(stockLocationId);
        if (StockLocationEntity.TYPE_WAREHOUSE.equals(location.getLocationType())) {
            throw new DirectWarehouseIssueForbiddenException();
        }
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

    @Transactional
    public void reserveQuantity(UUID itemId, UUID locationId, BigDecimal quantity) {
        validateQuantity(quantity);
        UUID tenantId = TenantContext.requireTenantId();
        requireActiveQuantityItem(itemId);
        requireActiveManageableLocation(locationId);
        StockBalanceEntity balance = stockBalanceRepository
                .findForUpdate(tenantId, itemId, locationId)
                .orElseThrow(() -> new InsufficientStockException(itemId, locationId, quantity, BigDecimal.ZERO));
        BigDecimal available = availableQuantity(balance);
        if (available.compareTo(quantity) < 0) {
            throw new InsufficientStockException(itemId, locationId, quantity, available);
        }
        balance.setQuantityReserved(balance.getQuantityReserved().add(quantity));
        stockBalanceRepository.save(balance);
    }

    @Transactional
    public void releaseReservation(UUID itemId, UUID locationId, BigDecimal quantity) {
        validateQuantity(quantity);
        UUID tenantId = TenantContext.requireTenantId();
        requireActiveItem(itemId);
        StockBalanceEntity balance = stockBalanceRepository
                .findForUpdate(tenantId, itemId, locationId)
                .orElseThrow(() -> new InsufficientStockException(itemId, locationId, quantity, BigDecimal.ZERO));
        if (balance.getQuantityReserved().compareTo(quantity) < 0) {
            throw new IllegalStateException("Reserved quantity would become negative");
        }
        balance.setQuantityReserved(balance.getQuantityReserved().subtract(quantity));
        stockBalanceRepository.save(balance);
    }

    @Transactional
    public void reserveCustody(UUID itemId, UUID custodyLocationId, UUID holderUserId, BigDecimal quantity) {
        validateQuantity(quantity);
        UUID tenantId = TenantContext.requireTenantId();
        requireActiveItem(itemId);
        StockLocationEntity location = assertActiveCustodyLocation(custodyLocationId);
        if (!holderUserId.equals(location.getHolderUserId())) {
            throw new MaterialRequestSeparationOfDutiesException("Only the custody holder can reserve held material");
        }
        StockBalanceEntity balance = stockBalanceRepository
                .findForUpdate(tenantId, itemId, custodyLocationId)
                .orElseThrow(() -> new InsufficientStockException(itemId, custodyLocationId, quantity, BigDecimal.ZERO));
        BigDecimal available = availableQuantity(balance);
        if (available.compareTo(quantity) < 0) {
            throw new InsufficientStockException(itemId, custodyLocationId, quantity, available);
        }
        balance.setQuantityReserved(balance.getQuantityReserved().add(quantity));
        stockBalanceRepository.save(balance);
    }

    @Transactional
    public void reserveAtLocation(UUID itemId, UUID locationId, BigDecimal quantity) {
        validateQuantity(quantity);
        UUID tenantId = TenantContext.requireTenantId();
        requireActiveItem(itemId);
        requireActiveManageableLocation(locationId);
        StockBalanceEntity balance = stockBalanceRepository
                .findForUpdate(tenantId, itemId, locationId)
                .orElseThrow(() -> new InsufficientStockException(itemId, locationId, quantity, BigDecimal.ZERO));
        BigDecimal available = availableQuantity(balance);
        if (available.compareTo(quantity) < 0) {
            throw new InsufficientStockException(itemId, locationId, quantity, available);
        }
        balance.setQuantityReserved(balance.getQuantityReserved().add(quantity));
        stockBalanceRepository.save(balance);
    }

    @Transactional
    public TransferMovements recordSerialUnitTransfer(
            UUID inventoryItemId,
            UUID fromLocationId,
            UUID toLocationId,
            String referenceNumber,
            String notes) {
        if (fromLocationId.equals(toLocationId)) {
            throw new IllegalArgumentException("Transfer source and destination must differ");
        }
        InventoryItemEntity item = requireActiveSerialItem(inventoryItemId);
        requireActiveManageableLocation(fromLocationId);
        requireActiveManageableLocation(toLocationId);
        decreaseBalance(item.getId(), fromLocationId, BigDecimal.ONE);
        StockMovementEntity outMovement = saveMovement(
                item.getId(),
                fromLocationId,
                StockMovementEntity.TYPE_TRANSFER_OUT,
                BigDecimal.ONE,
                referenceNumber,
                notes,
                null);
        increaseBalance(item.getId(), toLocationId, BigDecimal.ONE);
        StockMovementEntity inMovement = saveMovement(
                item.getId(),
                toLocationId,
                StockMovementEntity.TYPE_TRANSFER_IN,
                BigDecimal.ONE,
                referenceNumber,
                notes,
                outMovement.getId());
        outMovement.setRelatedMovementId(inMovement.getId());
        stockMovementRepository.save(outMovement);
        return new TransferMovements(outMovement, inMovement);
    }

    @Transactional
    public TransferMovements fulfillMaterialReservationTransfer(
            UUID inventoryItemId,
            UUID fromWarehouseId,
            UUID toCustodyLocationId,
            BigDecimal quantity,
            UUID materialRequestId,
            UUID recipientUserId,
            String referenceNumber,
            String notes) {
        validateQuantity(quantity);
        if (fromWarehouseId.equals(toCustodyLocationId)) {
            throw new IllegalArgumentException("Transfer source and destination must differ");
        }
        requireActiveQuantityItem(inventoryItemId);
        assertActiveReadableLocation(fromWarehouseId);
        assertActiveReadableLocation(toCustodyLocationId);
        UUID tenantId = TenantContext.requireTenantId();
        StockBalanceEntity fromBalance = stockBalanceRepository
                .findForUpdate(tenantId, inventoryItemId, fromWarehouseId)
                .orElseThrow(() -> new InsufficientStockException(
                        inventoryItemId, fromWarehouseId, quantity, BigDecimal.ZERO));
        if (fromBalance.getQuantityOnHand().compareTo(quantity) < 0
                || fromBalance.getQuantityReserved().compareTo(quantity) < 0) {
            throw new InsufficientStockException(
                    inventoryItemId,
                    fromWarehouseId,
                    quantity,
                    availableQuantity(fromBalance));
        }
        fromBalance.setQuantityOnHand(fromBalance.getQuantityOnHand().subtract(quantity));
        fromBalance.setQuantityReserved(fromBalance.getQuantityReserved().subtract(quantity));
        stockBalanceRepository.save(fromBalance);
        StockMovementEntity outMovement = saveMovement(
                inventoryItemId,
                fromWarehouseId,
                StockMovementEntity.TYPE_TRANSFER_OUT,
                quantity,
                referenceNumber,
                notes,
                null,
                materialRequestId,
                recipientUserId);
        increaseBalance(inventoryItemId, toCustodyLocationId, quantity);
        StockMovementEntity inMovement = saveMovement(
                inventoryItemId,
                toCustodyLocationId,
                StockMovementEntity.TYPE_TRANSFER_IN,
                quantity,
                referenceNumber,
                notes,
                outMovement.getId(),
                materialRequestId,
                recipientUserId);
        outMovement.setRelatedMovementId(inMovement.getId());
        stockMovementRepository.save(outMovement);
        return new TransferMovements(outMovement, inMovement);
    }

    @Transactional
    public TransferMovements fulfillSerialMaterialReservationTransfer(
            UUID inventoryItemId,
            UUID fromWarehouseId,
            UUID toCustodyLocationId,
            UUID materialRequestId,
            UUID recipientUserId,
            String referenceNumber,
            String notes) {
        requireActiveSerialItem(inventoryItemId);
        assertActiveReadableLocation(fromWarehouseId);
        assertActiveReadableLocation(toCustodyLocationId);
        UUID tenantId = TenantContext.requireTenantId();
        BigDecimal one = BigDecimal.ONE;
        StockBalanceEntity fromBalance = stockBalanceRepository
                .findForUpdate(tenantId, inventoryItemId, fromWarehouseId)
                .orElseThrow(() -> new InsufficientStockException(
                        inventoryItemId, fromWarehouseId, one, BigDecimal.ZERO));
        if (fromBalance.getQuantityOnHand().compareTo(one) < 0
                || fromBalance.getQuantityReserved().compareTo(one) < 0) {
            throw new InsufficientStockException(
                    inventoryItemId, fromWarehouseId, one, BigDecimal.ZERO);
        }
        fromBalance.setQuantityOnHand(fromBalance.getQuantityOnHand().subtract(one));
        fromBalance.setQuantityReserved(fromBalance.getQuantityReserved().subtract(one));
        stockBalanceRepository.save(fromBalance);
        StockMovementEntity outMovement = saveMovement(
                inventoryItemId,
                fromWarehouseId,
                StockMovementEntity.TYPE_TRANSFER_OUT,
                one,
                referenceNumber,
                notes,
                null,
                materialRequestId,
                recipientUserId);
        increaseBalance(inventoryItemId, toCustodyLocationId, one);
        StockMovementEntity inMovement = saveMovement(
                inventoryItemId,
                toCustodyLocationId,
                StockMovementEntity.TYPE_TRANSFER_IN,
                one,
                referenceNumber,
                notes,
                outMovement.getId(),
                materialRequestId,
                recipientUserId);
        outMovement.setRelatedMovementId(inMovement.getId());
        stockMovementRepository.save(outMovement);
        return new TransferMovements(outMovement, inMovement);
    }

    @Transactional
    public TransferMovements fulfillCustodyReservationTransfer(
            UUID inventoryItemId,
            UUID fromCustodyLocationId,
            UUID toCustodyLocationId,
            BigDecimal quantity,
            UUID recipientUserId,
            String referenceNumber,
            String notes) {
        validateQuantity(quantity);
        if (fromCustodyLocationId.equals(toCustodyLocationId)) {
            throw new IllegalArgumentException("Transfer source and destination must differ");
        }
        requireActiveQuantityItem(inventoryItemId);
        assertActiveCustodyLocation(fromCustodyLocationId);
        assertActiveCustodyLocation(toCustodyLocationId);
        UUID tenantId = TenantContext.requireTenantId();
        StockBalanceEntity fromBalance = stockBalanceRepository
                .findForUpdate(tenantId, inventoryItemId, fromCustodyLocationId)
                .orElseThrow(() -> new InsufficientStockException(
                        inventoryItemId, fromCustodyLocationId, quantity, BigDecimal.ZERO));
        if (fromBalance.getQuantityOnHand().compareTo(quantity) < 0
                || fromBalance.getQuantityReserved().compareTo(quantity) < 0) {
            throw new InsufficientStockException(
                    inventoryItemId, fromCustodyLocationId, quantity, availableQuantity(fromBalance));
        }
        fromBalance.setQuantityOnHand(fromBalance.getQuantityOnHand().subtract(quantity));
        fromBalance.setQuantityReserved(fromBalance.getQuantityReserved().subtract(quantity));
        stockBalanceRepository.save(fromBalance);
        StockMovementEntity outMovement = saveMovement(
                inventoryItemId,
                fromCustodyLocationId,
                StockMovementEntity.TYPE_TRANSFER_OUT,
                quantity,
                referenceNumber,
                notes,
                null,
                null,
                recipientUserId);
        increaseBalance(inventoryItemId, toCustodyLocationId, quantity);
        StockMovementEntity inMovement = saveMovement(
                inventoryItemId,
                toCustodyLocationId,
                StockMovementEntity.TYPE_TRANSFER_IN,
                quantity,
                referenceNumber,
                notes,
                outMovement.getId(),
                null,
                recipientUserId);
        outMovement.setRelatedMovementId(inMovement.getId());
        stockMovementRepository.save(outMovement);
        return new TransferMovements(outMovement, inMovement);
    }

    @Transactional
    public TransferMovements fulfillSerialCustodyReservationTransfer(
            UUID inventoryItemId,
            UUID fromCustodyLocationId,
            UUID toCustodyLocationId,
            UUID recipientUserId,
            String referenceNumber,
            String notes) {
        requireActiveSerialItem(inventoryItemId);
        assertActiveCustodyLocation(fromCustodyLocationId);
        assertActiveCustodyLocation(toCustodyLocationId);
        UUID tenantId = TenantContext.requireTenantId();
        BigDecimal one = BigDecimal.ONE;
        StockBalanceEntity fromBalance = stockBalanceRepository
                .findForUpdate(tenantId, inventoryItemId, fromCustodyLocationId)
                .orElseThrow(() -> new InsufficientStockException(
                        inventoryItemId, fromCustodyLocationId, one, BigDecimal.ZERO));
        if (fromBalance.getQuantityOnHand().compareTo(one) < 0
                || fromBalance.getQuantityReserved().compareTo(one) < 0) {
            throw new InsufficientStockException(
                    inventoryItemId, fromCustodyLocationId, one, BigDecimal.ZERO);
        }
        fromBalance.setQuantityOnHand(fromBalance.getQuantityOnHand().subtract(one));
        fromBalance.setQuantityReserved(fromBalance.getQuantityReserved().subtract(one));
        stockBalanceRepository.save(fromBalance);
        StockMovementEntity outMovement = saveMovement(
                inventoryItemId,
                fromCustodyLocationId,
                StockMovementEntity.TYPE_TRANSFER_OUT,
                one,
                referenceNumber,
                notes,
                null,
                null,
                recipientUserId);
        increaseBalance(inventoryItemId, toCustodyLocationId, one);
        StockMovementEntity inMovement = saveMovement(
                inventoryItemId,
                toCustodyLocationId,
                StockMovementEntity.TYPE_TRANSFER_IN,
                one,
                referenceNumber,
                notes,
                outMovement.getId(),
                null,
                recipientUserId);
        outMovement.setRelatedMovementId(inMovement.getId());
        stockMovementRepository.save(outMovement);
        return new TransferMovements(outMovement, inMovement);
    }

    @Transactional
    public TransferMovements returnMaterialFromCustody(
            UUID inventoryItemId,
            UUID fromCustodyLocationId,
            UUID toWarehouseId,
            BigDecimal quantity,
            UUID materialRequestId,
            UUID recipientUserId,
            String referenceNumber,
            String notes) {
        validateQuantity(quantity);
        if (fromCustodyLocationId.equals(toWarehouseId)) {
            throw new IllegalArgumentException("Transfer source and destination must differ");
        }
        requireActiveQuantityItem(inventoryItemId);
        assertActiveReadableLocation(fromCustodyLocationId);
        assertActiveReadableLocation(toWarehouseId);
        decreaseBalance(inventoryItemId, fromCustodyLocationId, quantity);
        StockMovementEntity outMovement = saveMovement(
                inventoryItemId,
                fromCustodyLocationId,
                StockMovementEntity.TYPE_TRANSFER_OUT,
                quantity,
                referenceNumber,
                notes,
                null,
                materialRequestId,
                recipientUserId);
        increaseBalance(inventoryItemId, toWarehouseId, quantity);
        StockMovementEntity inMovement = saveMovement(
                inventoryItemId,
                toWarehouseId,
                StockMovementEntity.TYPE_TRANSFER_IN,
                quantity,
                referenceNumber,
                notes,
                outMovement.getId(),
                materialRequestId,
                recipientUserId);
        outMovement.setRelatedMovementId(inMovement.getId());
        stockMovementRepository.save(outMovement);
        return new TransferMovements(outMovement, inMovement);
    }

    @Transactional
    public TransferMovements returnSerialMaterialFromCustody(
            UUID inventoryItemId,
            UUID fromCustodyLocationId,
            UUID toWarehouseId,
            UUID materialRequestId,
            UUID recipientUserId,
            String referenceNumber,
            String notes) {
        requireActiveSerialItem(inventoryItemId);
        assertActiveReadableLocation(fromCustodyLocationId);
        assertActiveReadableLocation(toWarehouseId);
        BigDecimal one = BigDecimal.ONE;
        decreaseBalance(inventoryItemId, fromCustodyLocationId, one);
        StockMovementEntity outMovement = saveMovement(
                inventoryItemId,
                fromCustodyLocationId,
                StockMovementEntity.TYPE_TRANSFER_OUT,
                one,
                referenceNumber,
                notes,
                null,
                materialRequestId,
                recipientUserId);
        increaseBalance(inventoryItemId, toWarehouseId, one);
        StockMovementEntity inMovement = saveMovement(
                inventoryItemId,
                toWarehouseId,
                StockMovementEntity.TYPE_TRANSFER_IN,
                one,
                referenceNumber,
                notes,
                outMovement.getId(),
                materialRequestId,
                recipientUserId);
        outMovement.setRelatedMovementId(inMovement.getId());
        stockMovementRepository.save(outMovement);
        return new TransferMovements(outMovement, inMovement);
    }

    @Transactional
    public StockMovementEntity recordCustodyIssue(
            UUID inventoryItemId,
            UUID custodyLocationId,
            BigDecimal quantity,
            UUID workOrderId,
            String referenceNumber,
            String notes) {
        validateQuantity(quantity);
        requireActiveQuantityItem(inventoryItemId);
        assertActiveReadableLocation(custodyLocationId);
        decreaseBalance(inventoryItemId, custodyLocationId, quantity);
        return saveMovement(
                inventoryItemId,
                custodyLocationId,
                StockMovementEntity.TYPE_ISSUE,
                quantity,
                referenceNumber,
                notes,
                null,
                null,
                null,
                workOrderId);
    }

    @Transactional
    public StockMovementEntity recordSerialCustodyIssue(
            UUID inventoryItemId,
            UUID custodyLocationId,
            UUID workOrderId,
            String referenceNumber,
            String notes) {
        requireActiveSerialItem(inventoryItemId);
        assertActiveReadableLocation(custodyLocationId);
        decreaseBalance(inventoryItemId, custodyLocationId, BigDecimal.ONE);
        return saveMovement(
                inventoryItemId,
                custodyLocationId,
                StockMovementEntity.TYPE_ISSUE,
                BigDecimal.ONE,
                referenceNumber,
                notes,
                null,
                null,
                null,
                workOrderId);
    }

    private static BigDecimal availableQuantity(StockBalanceEntity balance) {
        return balance.getQuantityOnHand().subtract(balance.getQuantityReserved());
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
        BigDecimal available = availableQuantity(balance);
        if (available.compareTo(quantity) < 0) {
            throw new InsufficientStockException(itemId, locationId, quantity, available);
        }
        balance.setQuantityOnHand(balance.getQuantityOnHand().subtract(quantity));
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
        return saveMovement(
                itemId,
                locationId,
                movementType,
                quantity,
                referenceNumber,
                notes,
                relatedMovementId,
                null,
                null,
                null);
    }

    private StockMovementEntity saveMovement(
            UUID itemId,
            UUID locationId,
            String movementType,
            BigDecimal quantity,
            String referenceNumber,
            String notes,
            UUID relatedMovementId,
            UUID materialRequestId,
            UUID recipientUserId) {
        return saveMovement(
                itemId,
                locationId,
                movementType,
                quantity,
                referenceNumber,
                notes,
                relatedMovementId,
                materialRequestId,
                recipientUserId,
                null);
    }

    private StockMovementEntity saveMovement(
            UUID itemId,
            UUID locationId,
            String movementType,
            BigDecimal quantity,
            String referenceNumber,
            String notes,
            UUID relatedMovementId,
            UUID materialRequestId,
            UUID recipientUserId,
            UUID workOrderId) {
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
        movement.setMaterialRequestId(materialRequestId);
        movement.setRecipientUserId(recipientUserId);
        movement.setWorkOrderId(workOrderId);
        return stockMovementRepository.save(movement);
    }

    private StockLocationEntity assertActiveCustodyLocation(UUID locationId) {
        UUID tenantId = TenantContext.requireTenantId();
        StockLocationEntity location = stockLocationRepository
                .findByTenantIdAndId(tenantId, locationId)
                .orElseThrow(() -> new StockLocationNotFoundException(locationId));
        if (!StockLocationEntity.STATUS_ACTIVE.equals(location.getStatus())
                || !StockLocationEntity.TYPE_CUSTODY.equals(location.getLocationType())) {
            throw new InactiveInventoryResourceException("Custody location is not active: " + locationId);
        }
        return location;
    }

    private StockLocationEntity assertActiveReadableLocation(UUID locationId) {
        StockLocationEntity location = stockLocationManagementService.get(locationId);
        if (!StockLocationEntity.STATUS_ACTIVE.equals(location.getStatus())) {
            throw new InactiveInventoryResourceException("Stock location is not active: " + locationId);
        }
        return location;
    }

    private static StockBalanceEntity newBalance(UUID tenantId, UUID itemId, UUID locationId) {
        StockBalanceEntity balance = new StockBalanceEntity();
        balance.setId(new StockBalanceEntity.StockBalanceId(tenantId, itemId, locationId));
        balance.setQuantityOnHand(BigDecimal.ZERO);
        balance.setQuantityReserved(BigDecimal.ZERO);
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

    private InventoryItemEntity requireActiveItem(UUID itemId) {
        UUID tenantId = TenantContext.requireTenantId();
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, itemId)
                .orElseThrow(() -> new InventoryItemNotFoundException(itemId));
        if (!InventoryItemEntity.STATUS_ACTIVE.equals(item.getStatus())) {
            throw new InactiveInventoryResourceException("Inventory item is not active: " + itemId);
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
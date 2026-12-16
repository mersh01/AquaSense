package com.aquasense.inventory.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.inventory.infrastructure.InventorySerialUnitEntity;
import com.aquasense.inventory.infrastructure.InventorySerialUnitRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class InventorySerialUnitService {

    private final InventorySerialUnitRepository serialUnitRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final StockMovementService stockMovementService;
    private final StockLocationManagementService stockLocationManagementService;
    private final DeviceQueryApi deviceQueryApi;

    public InventorySerialUnitService(
            InventorySerialUnitRepository serialUnitRepository,
            InventoryItemRepository inventoryItemRepository,
            StockMovementService stockMovementService,
            StockLocationManagementService stockLocationManagementService,
            DeviceQueryApi deviceQueryApi) {
        this.serialUnitRepository = serialUnitRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.stockMovementService = stockMovementService;
        this.stockLocationManagementService = stockLocationManagementService;
        this.deviceQueryApi = deviceQueryApi;
    }

    @Transactional(readOnly = true)
    public Page<InventorySerialUnitEntity> search(
            String q, UUID inventoryItemId, UUID stockLocationId, String status, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return serialUnitRepository.search(tenantId, q, inventoryItemId, stockLocationId, status, pageable);
    }

    @Transactional(readOnly = true)
    public InventorySerialUnitEntity get(UUID unitId) {
        UUID tenantId = TenantContext.requireTenantId();
        return serialUnitRepository
                .findByTenantIdAndId(tenantId, unitId)
                .orElseThrow(() -> new InventorySerialUnitNotFoundException(unitId));
    }

    @Transactional
    public InventorySerialUnitEntity receive(
            UUID inventoryItemId, UUID stockLocationId, String serialNumber, String referenceNumber) {
        UUID tenantId = TenantContext.requireTenantId();
        InventoryItemEntity item = inventoryItemRepository
                .findByTenantIdAndId(tenantId, inventoryItemId)
                .orElseThrow(() -> new InventoryItemNotFoundException(inventoryItemId));
        if (!item.isTracksSerial()) {
            throw new NonSerialInventoryItemException(inventoryItemId);
        }
        if (!InventoryItemEntity.STATUS_ACTIVE.equals(item.getStatus())) {
            throw new InactiveInventoryResourceException("Inventory item is not active: " + inventoryItemId);
        }
        stockLocationManagementService.get(stockLocationId);
        stockLocationManagementService.assertManageAccess(stockLocationId);
        if (serialUnitRepository.existsByTenantIdAndSerialNumber(tenantId, serialNumber)) {
            throw new DuplicateSerialNumberException(serialNumber);
        }
        stockMovementService.recordSerialUnitReceipt(
                inventoryItemId, stockLocationId, referenceNumber, "Serial receive " + serialNumber);
        InventorySerialUnitEntity unit = new InventorySerialUnitEntity();
        unit.setTenantId(tenantId);
        unit.setInventoryItemId(inventoryItemId);
        unit.setSerialNumber(serialNumber);
        unit.setStockLocationId(stockLocationId);
        unit.setStatus(InventorySerialUnitEntity.STATUS_IN_STOCK);
        return serialUnitRepository.save(unit);
    }

    @Transactional
    public InventorySerialUnitEntity linkToDevice(UUID unitId, UUID deviceId) {
        UUID tenantId = TenantContext.requireTenantId();
        InventorySerialUnitEntity unit = get(unitId);
        if (!InventorySerialUnitEntity.STATUS_IN_STOCK.equals(unit.getStatus())) {
            throw new IllegalStateException("Only in-stock serial units can be linked to a device");
        }
        DeviceQueryApi.DeviceSerialRef device = deviceQueryApi
                .findSerialByDeviceId(tenantId, deviceId)
                .orElseThrow(() -> new UnknownDeviceForSerialLinkException(deviceId));
        if (!unit.getSerialNumber().equals(device.serialNumber())) {
            throw new SerialDeviceMismatchException(unit.getSerialNumber(), device.serialNumber());
        }
        UUID locationId = unit.getStockLocationId();
        stockLocationManagementService.assertManageAccess(locationId);
        stockMovementService.recordSerialUnitIssue(
                unit.getInventoryItemId(), locationId, "SERIAL-LINK", "Issued for device " + deviceId);
        unit.setStatus(InventorySerialUnitEntity.STATUS_INSTALLED);
        unit.setDeviceId(deviceId);
        unit.setStockLocationId(null);
        unit.setLinkedAt(Instant.now());
        return serialUnitRepository.save(unit);
    }
}
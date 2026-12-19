package com.aquasense.inventory.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.inventory.api.FieldStockApi;
import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.inventory.infrastructure.InventorySerialUnitEntity;
import com.aquasense.inventory.infrastructure.InventorySerialUnitRepository;
import com.aquasense.inventory.infrastructure.InventorySerialUnitRepository.FieldCandidate;
import com.aquasense.inventory.infrastructure.StockLocationEntity;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class InventorySerialUnitService implements FieldStockApi {

    private static final int MAX_FIELD_METERS = 100;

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
        InventorySerialUnitEntity unit = lockInStock(unitId);
        UUID tenantId = TenantContext.requireTenantId();
        DeviceQueryApi.DeviceSerialRef device = deviceQueryApi
                .findSerialByDeviceId(tenantId, deviceId)
                .orElseThrow(() -> new UnknownDeviceForSerialLinkException(deviceId));
        if (!unit.getSerialNumber().equals(device.serialNumber())) {
            throw new SerialDeviceMismatchException(unit.getSerialNumber(), device.serialNumber());
        }
        unit.setDeviceId(deviceId);
        unit.setLinkedAt(Instant.now());
        return issue(unit, "SERIAL-LINK");
    }

    @Transactional
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('inventory.serial.manage')")
    public InventorySerialUnitEntity prepareForField(UUID unitId, UUID deviceId) {
        InventorySerialUnitEntity unit = lockInStock(unitId);
        var location = stockLocationManagementService.get(unit.getStockLocationId());
        stockLocationManagementService.assertManageAccess(unit.getStockLocationId());
        if (!StockLocationEntity.STATUS_ACTIVE.equals(location.getStatus())) {
            throw new InactiveInventoryResourceException("Stock location is not active");
        }
        requireAvailableDevice(deviceId, unit.getSerialNumber());
        if (unit.getDeviceId() == null) {
            unit.setDeviceId(deviceId);
            unit.setLinkedAt(Instant.now());
        } else if (!deviceId.equals(unit.getDeviceId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Serial is already linked to another meter");
        }
        return unit;
    }

    @Override
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('inventory.serial.read') "
            + "and @permissionAuthorizer.hasTenantPermission('device.read')")
    @Transactional(readOnly = true)
    public List<Meter> available(UUID organizationUnitId, String query, int limit) {
        UUID tenantId = TenantContext.requireTenantId();
        stockLocationManagementService.assertOrganizationReadable(tenantId, organizationUnitId);
        String search = query == null ? "" : query.strip();
        if (limit <= 0 || search.length() > 150) {
            return List.of();
        }
        int size = Math.min(limit, MAX_FIELD_METERS);
        List<Meter> result = new ArrayList<>(size);
        // Eligibility can change after linking. Check bounded batches without exposing stale devices.
        PageRequest page = PageRequest.of(0, MAX_FIELD_METERS);
        while (result.size() < size) {
            var candidates = serialUnitRepository.fieldCandidates(tenantId, organizationUnitId, search, page);
            if (candidates.isEmpty()) {
                break;
            }
            var ids = candidates.stream().map(FieldCandidate::getDeviceId).collect(Collectors.toSet());
            var devices = deviceQueryApi.findAvailableMeters(ids);
            for (var candidate : candidates) {
                var device = devices.get(candidate.getDeviceId());
                if (device != null && candidate.getSerialNumber().equals(device.serialNumber())) {
                    result.add(new Meter(candidate.getUnitId(), candidate.getDeviceId(),
                            candidate.getSerialNumber(), device.model()));
                    if (result.size() == size) {
                        break;
                    }
                }
            }
            if (candidates.size() < page.getPageSize()) {
                break;
            }
            page = page.next();
        }
        return result;
    }

    @Override
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('inventory.serial.manage') "
            + "and @permissionAuthorizer.hasTenantPermission('inventory.movement.manage')")
    @Transactional
    public Meter claim(UUID organizationUnitId, UUID unitId, String serialNumber) {
        stockLocationManagementService.assertOrganizationReadable(TenantContext.requireTenantId(), organizationUnitId);
        InventorySerialUnitEntity unit = lockInStock(unitId);
        var location = stockLocationManagementService.get(unit.getStockLocationId());
        if (!location.getOrganizationUnitId().equals(organizationUnitId)) {
            throw new InventorySerialUnitNotFoundException(unitId);
        }
        if (unit.getDeviceId() == null || !unit.getSerialNumber().equals(serialNumber)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Meter is not linked or serial does not match");
        }
        var device = requireAvailableDevice(unit.getDeviceId(), serialNumber);
        issue(unit, "FIELD-CLAIM");
        return new Meter(unitId, unit.getDeviceId(), unit.getSerialNumber(), device.model());
    }

    private DeviceQueryApi.AvailableMeter requireAvailableDevice(UUID deviceId, String serialNumber) {
        var device = deviceQueryApi.findAvailableMeters(Set.of(deviceId)).get(deviceId);
        if (device == null || !serialNumber.equals(device.serialNumber())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Linked meter is unavailable or serial does not match");
        }
        return device;
    }

    private InventorySerialUnitEntity lockInStock(UUID unitId) {
        var unit = serialUnitRepository.findForUpdate(TenantContext.requireTenantId(), unitId)
                .orElseThrow(() -> new InventorySerialUnitNotFoundException(unitId));
        if (!InventorySerialUnitEntity.STATUS_IN_STOCK.equals(unit.getStatus()) || unit.getStockLocationId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Serial unit is not in stock");
        }
        return unit;
    }

    private InventorySerialUnitEntity issue(InventorySerialUnitEntity unit, String reference) {
        stockMovementService.recordSerialUnitIssue(
                unit.getInventoryItemId(), unit.getStockLocationId(), reference, "Issued for device " + unit.getDeviceId());
        unit.setStatus(InventorySerialUnitEntity.STATUS_INSTALLED);
        unit.setStockLocationId(null);
        return serialUnitRepository.save(unit);
    }
}
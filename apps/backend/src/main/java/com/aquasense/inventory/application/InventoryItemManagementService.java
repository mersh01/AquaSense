package com.aquasense.inventory.application;

import com.aquasense.inventory.infrastructure.InventoryItemEntity;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class InventoryItemManagementService {

    private final InventoryItemRepository inventoryItemRepository;

    public InventoryItemManagementService(InventoryItemRepository inventoryItemRepository) {
        this.inventoryItemRepository = inventoryItemRepository;
    }

    @Transactional(readOnly = true)
    public Page<InventoryItemEntity> search(String q, String status, String category, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return inventoryItemRepository.search(tenantId, q, status, category, pageable);
    }

    @Transactional(readOnly = true)
    public InventoryItemEntity get(UUID itemId) {
        UUID tenantId = TenantContext.requireTenantId();
        return inventoryItemRepository
                .findByTenantIdAndId(tenantId, itemId)
                .orElseThrow(() -> new InventoryItemNotFoundException(itemId));
    }

    @Transactional
    public InventoryItemEntity create(
            String itemCode,
            String name,
            String category,
            String unitOfMeasure,
            boolean tracksSerial,
            BigDecimal minimumStock) {
        UUID tenantId = TenantContext.requireTenantId();
        if (inventoryItemRepository.existsByTenantIdAndItemCode(tenantId, itemCode)) {
            throw new DuplicateInventoryItemCodeException(itemCode);
        }
        InventoryItemEntity entity = new InventoryItemEntity();
        entity.setTenantId(tenantId);
        entity.setItemCode(itemCode);
        entity.setName(name);
        entity.setCategory(category);
        entity.setUnitOfMeasure(unitOfMeasure);
        entity.setTracksSerial(tracksSerial);
        entity.setMinimumStock(minimumStock);
        entity.setStatus(InventoryItemEntity.STATUS_ACTIVE);
        return inventoryItemRepository.save(entity);
    }

    @Transactional
    public InventoryItemEntity update(
            UUID itemId,
            String name,
            String category,
            String unitOfMeasure,
            Boolean tracksSerial,
            BigDecimal minimumStock,
            String status) {
        InventoryItemEntity entity = get(itemId);
        if (name != null) {
            entity.setName(name);
        }
        if (category != null) {
            entity.setCategory(category);
        }
        if (unitOfMeasure != null) {
            entity.setUnitOfMeasure(unitOfMeasure);
        }
        if (tracksSerial != null) {
            entity.setTracksSerial(tracksSerial);
        }
        if (minimumStock != null) {
            entity.setMinimumStock(minimumStock);
        }
        if (status != null) {
            entity.setStatus(status);
        }
        return inventoryItemRepository.save(entity);
    }
}
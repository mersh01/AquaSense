package com.aquasense.inventory.application;

import com.aquasense.inventory.api.InventoryItemLookupApi;
import com.aquasense.inventory.infrastructure.InventoryItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class InventoryItemLookupService implements InventoryItemLookupApi {

    private final InventoryItemRepository inventoryItemRepository;

    public InventoryItemLookupService(InventoryItemRepository inventoryItemRepository) {
        this.inventoryItemRepository = inventoryItemRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, ItemLabel> labelsForItems(UUID tenantId, Collection<UUID> inventoryItemIds) {
        if (inventoryItemIds == null || inventoryItemIds.isEmpty()) {
            return Map.of();
        }
        return inventoryItemRepository.findByTenantIdAndIdIn(tenantId, inventoryItemIds).stream()
                .collect(Collectors.toMap(
                        item -> item.getId(),
                        item -> new ItemLabel(item.getItemCode(), item.getName()),
                        (a, b) -> a));
    }
}
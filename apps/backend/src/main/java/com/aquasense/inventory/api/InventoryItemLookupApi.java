package com.aquasense.inventory.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Read-only inventory item labels for other modules (portal, field work). */
public interface InventoryItemLookupApi {

    Map<UUID, ItemLabel> labelsForItems(UUID tenantId, Collection<UUID> inventoryItemIds);

    record ItemLabel(String itemCode, String name) {}
}
package com.aquasense.inventory.api;

import java.util.List;
import java.util.UUID;

public interface FieldStockApi {

    List<Meter> available(UUID organizationUnitId, String query, int limit);

    /** Issues the inventory unit, without changing device activation or connection history. */
    Meter claim(UUID organizationUnitId, UUID unitId, String serialNumber);

    record Meter(UUID unitId, UUID deviceId, String serialNumber, String model) {}
}

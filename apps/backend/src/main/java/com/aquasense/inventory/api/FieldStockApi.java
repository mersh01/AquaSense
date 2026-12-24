package com.aquasense.inventory.api;

import java.util.List;
import java.util.UUID;

public interface FieldStockApi {

    List<Meter> available(UUID holderUserId, UUID organizationUnitId, String query, int limit);

    /**
     * Issues the inventory unit from the holder's custody onto a work order, without changing device activation or
     * connection history until field install processing runs.
     */
    Meter claim(
            UUID holderUserId, UUID organizationUnitId, UUID unitId, String serialNumber, UUID workOrderId);

    /** Manager processing of an approved review; actor need not be the custody holder. */
    Meter consumeHeldForWorkOrder(
            UUID holderUserId, UUID organizationUnitId, UUID unitId, String serialNumber, UUID workOrderId);

    record Meter(UUID unitId, UUID deviceId, String serialNumber, String model) {}
}

package com.aquasense.maintenance.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface MaintenanceWorkOrderEvidenceQueryApi {

    List<WorkOrderPartUsedSummary> listPartsUsedOnWorkOrder(UUID tenantId, UUID workOrderId);

    record WorkOrderPartUsedSummary(
            UUID inventoryItemId, BigDecimal quantity, String notes, UUID stockMovementId) {}
}
package com.aquasense.inventory.api;

import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped work order lookup used when submitting material requests. */
public interface MaterialRequestWorkOrderApi {

    Optional<WorkOrderMaterialRef> findWorkOrder(UUID tenantId, UUID workOrderId);

    record WorkOrderMaterialRef(UUID id, UUID organizationUnitId, UUID assignedTo, String status) {}
}

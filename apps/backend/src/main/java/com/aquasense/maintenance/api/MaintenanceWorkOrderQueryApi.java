package com.aquasense.maintenance.api;

import java.util.Optional;
import java.util.UUID;

public interface MaintenanceWorkOrderQueryApi {

    Optional<WorkOrderLinkRef> findWorkOrder(UUID tenantId, UUID workOrderId);

    record WorkOrderLinkRef(UUID id, UUID organizationUnitId, UUID serviceConnectionId) {}
}
package com.aquasense.inventory.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped work order lookup used when submitting material requests. */
public interface MaterialRequestWorkOrderApi {

    Optional<WorkOrderMaterialRef> findWorkOrder(UUID tenantId, UUID workOrderId);

    List<OpenAssignedWorkOrder> listOpenAssignedTo(UUID tenantId, UUID userId, UUID organizationUnitId);

    Map<UUID, String> workOrderNumbers(UUID tenantId, Collection<UUID> workOrderIds);

    record WorkOrderMaterialRef(UUID id, UUID organizationUnitId, UUID assignedTo, String status) {}

    record OpenAssignedWorkOrder(
            UUID id,
            String number,
            String issueType,
            String connectionAddress,
            String status,
            UUID organizationUnitId) {}
}

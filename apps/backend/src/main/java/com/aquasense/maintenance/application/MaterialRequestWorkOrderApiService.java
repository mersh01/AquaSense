package com.aquasense.maintenance.application;

import com.aquasense.inventory.api.MaterialRequestWorkOrderApi;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class MaterialRequestWorkOrderApiService implements MaterialRequestWorkOrderApi {

    private final WorkOrderRepository workOrderRepository;

    public MaterialRequestWorkOrderApiService(WorkOrderRepository workOrderRepository) {
        this.workOrderRepository = workOrderRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkOrderMaterialRef> findWorkOrder(UUID tenantId, UUID workOrderId) {
        return workOrderRepository
                .findByTenantIdAndId(tenantId, workOrderId)
                .map(workOrder -> new WorkOrderMaterialRef(
                        workOrder.getId(),
                        workOrder.getOrganizationUnitId(),
                        workOrder.getAssignedTo(),
                        workOrder.getStatus()));
    }
}

package com.aquasense.maintenance.application;

import com.aquasense.maintenance.api.MaintenanceWorkOrderQueryApi;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class MaintenanceWorkOrderQueryApiService implements MaintenanceWorkOrderQueryApi {

    private final WorkOrderRepository workOrderRepository;
    private final MaintenanceRequestRepository maintenanceRequestRepository;

    public MaintenanceWorkOrderQueryApiService(
            WorkOrderRepository workOrderRepository,
            MaintenanceRequestRepository maintenanceRequestRepository) {
        this.workOrderRepository = workOrderRepository;
        this.maintenanceRequestRepository = maintenanceRequestRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkOrderLinkRef> findWorkOrder(UUID tenantId, UUID workOrderId) {
        return workOrderRepository
                .findByTenantIdAndId(tenantId, workOrderId)
                .map(workOrder -> toRef(tenantId, workOrder));
    }

    private WorkOrderLinkRef toRef(UUID tenantId, WorkOrderEntity workOrder) {
        UUID connectionId = maintenanceRequestRepository
                .findByTenantIdAndId(tenantId, workOrder.getMaintenanceRequestId())
                .map(MaintenanceRequestEntity::getServiceConnectionId)
                .orElse(null);
        return new WorkOrderLinkRef(workOrder.getId(), workOrder.getOrganizationUnitId(), connectionId);
    }
}
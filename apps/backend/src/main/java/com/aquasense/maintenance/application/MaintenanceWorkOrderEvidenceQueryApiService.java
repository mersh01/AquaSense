package com.aquasense.maintenance.application;

import com.aquasense.maintenance.api.MaintenanceWorkOrderEvidenceQueryApi;
import com.aquasense.maintenance.infrastructure.WorkOrderPartUsedEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderPartUsedRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class MaintenanceWorkOrderEvidenceQueryApiService implements MaintenanceWorkOrderEvidenceQueryApi {

    private final WorkOrderPartUsedRepository workOrderPartUsedRepository;

    public MaintenanceWorkOrderEvidenceQueryApiService(WorkOrderPartUsedRepository workOrderPartUsedRepository) {
        this.workOrderPartUsedRepository = workOrderPartUsedRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkOrderPartUsedSummary> listPartsUsedOnWorkOrder(UUID tenantId, UUID workOrderId) {
        return workOrderPartUsedRepository.findByTenantIdAndWorkOrderIdOrderByIdAsc(tenantId, workOrderId).stream()
                .map(MaintenanceWorkOrderEvidenceQueryApiService::toSummary)
                .toList();
    }

    private static WorkOrderPartUsedSummary toSummary(WorkOrderPartUsedEntity entity) {
        return new WorkOrderPartUsedSummary(
                entity.getInventoryItemId(), entity.getQuantity(), entity.getNotes(), entity.getStockMovementId());
    }
}
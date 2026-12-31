package com.aquasense.maintenance.application;

import com.aquasense.inventory.api.MaterialRequestWorkOrderApi;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MaterialRequestWorkOrderApiService implements MaterialRequestWorkOrderApi {

    private final WorkOrderRepository workOrderRepository;
    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final WorkOrderConnectionAddressService connectionAddressService;

    public MaterialRequestWorkOrderApiService(
            WorkOrderRepository workOrderRepository,
            MaintenanceRequestRepository maintenanceRequestRepository,
            WorkOrderConnectionAddressService connectionAddressService) {
        this.workOrderRepository = workOrderRepository;
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.connectionAddressService = connectionAddressService;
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

    @Override
    @Transactional(readOnly = true)
    public List<OpenAssignedWorkOrder> listOpenAssignedTo(UUID tenantId, UUID userId, UUID organizationUnitId) {
        List<WorkOrderEntity> orders =
                workOrderRepository.findOpenAssigned(tenantId, userId, organizationUnitId);
        if (orders.isEmpty()) {
            return List.of();
        }
        Map<UUID, MaintenanceRequestEntity> requests = maintenanceRequestRepository
                .findByTenantIdAndIdIn(
                        tenantId,
                        orders.stream().map(WorkOrderEntity::getMaintenanceRequestId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(MaintenanceRequestEntity::getId, Function.identity()));
        return orders.stream()
                .map(order -> {
                    MaintenanceRequestEntity request = requests.get(order.getMaintenanceRequestId());
                    return new OpenAssignedWorkOrder(
                            order.getId(),
                            order.getWorkOrderNumber(),
                            request == null ? null : request.getIssueType(),
                            request == null
                                    ? null
                                    : connectionAddressService.address(
                                            tenantId,
                                            order.getOrganizationUnitId(),
                                            request.getServiceConnectionId()),
                            order.getStatus(),
                            order.getOrganizationUnitId());
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> workOrderNumbers(UUID tenantId, Collection<UUID> workOrderIds) {
        if (workOrderIds == null || workOrderIds.isEmpty()) {
            return Map.of();
        }
        return workOrderRepository.findByTenantIdAndIdIn(tenantId, workOrderIds).stream()
                .filter(order -> order.getWorkOrderNumber() != null && !order.getWorkOrderNumber().isBlank())
                .collect(Collectors.toMap(WorkOrderEntity::getId, WorkOrderEntity::getWorkOrderNumber, (a, b) -> a));
    }
}

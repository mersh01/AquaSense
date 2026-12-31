package com.aquasense.maintenance.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.identity.api.IdentityUserQueryApi;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class WorkOrderViewService {

    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final WorkOrderConnectionAddressService connectionAddressService;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final DeviceQueryApi deviceQueryApi;
    private final IdentityUserQueryApi identityUserQueryApi;

    public WorkOrderViewService(
            MaintenanceRequestRepository maintenanceRequestRepository,
            WorkOrderConnectionAddressService connectionAddressService,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            DeviceQueryApi deviceQueryApi,
            IdentityUserQueryApi identityUserQueryApi) {
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.connectionAddressService = connectionAddressService;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.deviceQueryApi = deviceQueryApi;
        this.identityUserQueryApi = identityUserQueryApi;
    }

    @Transactional(readOnly = true)
    public WorkOrderView view(WorkOrderEntity workOrder) {
        return views(List.of(workOrder)).getFirst();
    }

    @Transactional(readOnly = true)
    public Page<WorkOrderView> views(Page<WorkOrderEntity> page) {
        Map<UUID, WorkOrderView> mapped = views(page.getContent()).stream()
                .collect(Collectors.toMap(WorkOrderView::id, Function.identity()));
        return page.map(entity -> mapped.get(entity.getId()));
    }

    private List<WorkOrderView> views(Collection<WorkOrderEntity> workOrders) {
        if (workOrders.isEmpty()) {
            return List.of();
        }
        UUID tenantId = workOrders.iterator().next().getTenantId();
        List<UUID> requestIds = workOrders.stream()
                .map(WorkOrderEntity::getMaintenanceRequestId)
                .distinct()
                .toList();
        Map<UUID, MaintenanceRequestEntity> requests = maintenanceRequestRepository
                .findByTenantIdAndIdIn(tenantId, requestIds)
                .stream()
                .collect(Collectors.toMap(MaintenanceRequestEntity::getId, Function.identity()));
        List<UUID> connectionIds = requests.values().stream()
                .map(MaintenanceRequestEntity::getServiceConnectionId)
                .filter(id -> id != null)
                .distinct()
                .toList();
        Map<UUID, String> connectionNumbers = connectionIds.isEmpty()
                ? Map.of()
                : serviceConnectionQueryApi.connectionNumbers(tenantId, connectionIds);
        List<UUID> assigneeIds = workOrders.stream()
                .map(WorkOrderEntity::getAssignedTo)
                .filter(id -> id != null)
                .distinct()
                .toList();
        Map<UUID, String> assigneeNames = assigneeIds.isEmpty()
                ? Map.of()
                : identityUserQueryApi.summarizeUsers(assigneeIds).stream()
                        .collect(Collectors.toMap(
                                IdentityUserQueryApi.UserSummary::id,
                                user -> user.fullName() == null || user.fullName().isBlank()
                                        ? user.email()
                                        : user.fullName(),
                                (a, b) -> a));
        return workOrders.stream().map(workOrder -> {
            MaintenanceRequestEntity request = requests.get(workOrder.getMaintenanceRequestId());
            String issueType = request == null ? null : request.getIssueType();
            String connectionAddress = request == null
                    ? null
                    : connectionAddressService.address(
                            tenantId, workOrder.getOrganizationUnitId(), request.getServiceConnectionId());
            String connectionNumber = request == null || request.getServiceConnectionId() == null
                    ? null
                    : connectionNumbers.get(request.getServiceConnectionId());
            String deviceSerial = request == null || request.getDeviceId() == null
                    ? null
                    : deviceQueryApi.findSerialByDeviceId(tenantId, request.getDeviceId())
                            .map(DeviceQueryApi.DeviceSerialRef::serialNumber)
                            .orElse(null);
            return new WorkOrderView(
                    workOrder.getId(),
                    workOrder.getWorkOrderNumber(),
                    workOrder.getMaintenanceRequestId(),
                    workOrder.getAssignedTo(),
                    workOrder.getAssignedTo() == null ? null : assigneeNames.get(workOrder.getAssignedTo()),
                    workOrder.getOrganizationUnitId(),
                    workOrder.getStatus(),
                    issueType,
                    connectionNumber,
                    deviceSerial,
                    connectionAddress,
                    workOrder.getScheduledAt(),
                    workOrder.getCompletedAt(),
                    workOrder.getNotes(),
                    workOrder.getSiteLatitude(),
                    workOrder.getSiteLongitude(),
                    workOrder.getSiteLocationSource(),
                    workOrder.getSiteLocationAccuracyMeters(),
                    workOrder.getCreatedAt(),
                    workOrder.getUpdatedAt());
        }).toList();
    }

    public record WorkOrderView(
            UUID id,
            String number,
            UUID maintenanceRequestId,
            UUID assignedTo,
            String assignedToName,
            UUID organizationUnitId,
            String status,
            String issueType,
            String connectionNumber,
            String deviceSerial,
            String connectionAddress,
            Instant scheduledAt,
            Instant completedAt,
            String notes,
            BigDecimal siteLatitude,
            BigDecimal siteLongitude,
            String siteLocationSource,
            BigDecimal siteLocationAccuracyMeters,
            Instant createdAt,
            Instant updatedAt) {}
}

package com.aquasense.maintenance.application;

import com.aquasense.maintenance.api.MaintenanceCustomerRequestApi;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class MaintenanceCustomerRequestService implements MaintenanceCustomerRequestApi {

    private final MaintenanceRequestRepository requestRepository;
    private final WorkOrderRepository workOrderRepository;

    public MaintenanceCustomerRequestService(
            MaintenanceRequestRepository requestRepository, WorkOrderRepository workOrderRepository) {
        this.requestRepository = requestRepository;
        this.workOrderRepository = workOrderRepository;
    }

    @Override
    @Transactional
    public CustomerServiceRequestRef createForConnection(
            UUID tenantId,
            UUID actorUserId,
            UUID serviceConnectionId,
            String issueType,
            String description,
            String priority) {
        MaintenanceRequestEntity entity = new MaintenanceRequestEntity();
        entity.setTenantId(tenantId);
        entity.setServiceConnectionId(serviceConnectionId);
        entity.setReportedBy(actorUserId);
        entity.setIssueType(MaintenanceIssueTypes.requireAllowed(issueType));
        entity.setDescription(description.trim());
        entity.setPriority(priority != null && !priority.isBlank() ? priority.trim().toUpperCase() : "NORMAL");
        entity.setStatus(MaintenanceRequestEntity.STATUS_OPEN);
        return toRef(requestRepository.save(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerServiceRequestRef> listForConnections(
            UUID tenantId, Collection<UUID> serviceConnectionIds, Pageable pageable) {
        if (serviceConnectionIds == null || serviceConnectionIds.isEmpty()) {
            return Page.empty(pageable);
        }
        return requestRepository
                .findByTenantIdAndServiceConnectionIdInOrderByCreatedAtDesc(
                        tenantId, serviceConnectionIds, pageable)
                .map(this::toRef);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerServiceRequestRef> findForConnections(
            UUID tenantId, UUID requestId, Collection<UUID> serviceConnectionIds) {
        if (serviceConnectionIds == null || serviceConnectionIds.isEmpty()) {
            return Optional.empty();
        }
        return requestRepository
                .findByTenantIdAndIdAndServiceConnectionIdIn(tenantId, requestId, serviceConnectionIds)
                .map(this::toRef);
    }

    private CustomerServiceRequestRef toRef(MaintenanceRequestEntity r) {
        List<WorkOrderEntity> workOrders =
                workOrderRepository.findByTenantIdAndMaintenanceRequestIdOrderByCreatedAtDesc(
                        r.getTenantId(), r.getId());
        WorkOrderEntity latestWo = workOrders.isEmpty() ? null : workOrders.get(0);
        return new CustomerServiceRequestRef(
                r.getId(),
                r.getServiceConnectionId(),
                r.getIssueType(),
                r.getDescription(),
                r.getPriority(),
                r.getStatus(),
                latestWo != null ? latestWo.getId() : null,
                latestWo != null ? latestWo.getStatus() : null,
                latestWo != null ? latestWo.getScheduledAt() : null,
                latestWo != null ? latestWo.getCompletedAt() : null,
                r.getCreatedAt(),
                r.getUpdatedAt());
    }
}

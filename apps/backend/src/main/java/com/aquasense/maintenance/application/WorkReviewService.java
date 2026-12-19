package com.aquasense.maintenance.application;

import com.aquasense.maintenance.api.WorkReviewApi;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import com.aquasense.shared.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(propagation = Propagation.MANDATORY)
class WorkReviewService implements WorkReviewApi {
    private final EntityManager em;
    private final WorkOrderRepository repository;
    private final WorkOrderManagementService orders;

    WorkReviewService(EntityManager em, WorkOrderRepository repository, WorkOrderManagementService orders) {
        this.em = em;
        this.repository = repository;
        this.orders = orders;
    }

    @Override
    public Snapshot lock(UUID orderId) {
        var tenant = TenantContext.requireTenantId();
        var order = repository.findLockedByTenantIdAndId(tenant, orderId)
                .orElseThrow(() -> new WorkOrderNotFoundException(orderId));
        var request = em.createQuery(
                        "select r from MaintenanceRequestEntity r where r.tenantId = :tenant and r.id = :id",
                        MaintenanceRequestEntity.class).setParameter("tenant", tenant)
                .setParameter("id", order.getMaintenanceRequestId())
                .setLockMode(LockModeType.PESSIMISTIC_READ).getSingleResult();
        return new Snapshot(order.getAssignedTo(), order.getOrganizationUnitId(), request.getServiceConnectionId(),
                request.getIssueType(), order.getStatus(), request.getStatus(), order.getUpdatedAt());
    }

    @Override
    public void complete(UUID orderId) {
        orders.updateStatus(orderId, WorkOrderEntity.STATUS_COMPLETED, null);
    }
}

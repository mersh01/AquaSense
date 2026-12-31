package com.aquasense.maintenance.application;

import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderStatusHistoryEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderStatusHistoryRepository;
import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class WorkOrderManagementService {

    private static final Set<String> ALLOWED_TRANSITIONS = Set.of(
            WorkOrderEntity.STATUS_SCHEDULED,
            WorkOrderEntity.STATUS_ASSIGNED,
            WorkOrderEntity.STATUS_IN_PROGRESS,
            WorkOrderEntity.STATUS_COMPLETED,
            WorkOrderEntity.STATUS_CANCELLED);

    private final WorkOrderRepository workOrderRepository;
    private final WorkOrderStatusHistoryRepository statusHistoryRepository;
    private final MaintenanceRequestManagementService maintenanceRequestManagementService;
    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final MaintenanceAccessContext maintenanceAccessContext;
    private final TechnicianAssignmentService technicianAssignmentService;
    private final PreventiveMaintenanceScheduleService preventiveMaintenanceScheduleService;
    private final AuthorizationApi authorizationApi;
    private final WorkOrderNumberAllocator workOrderNumberAllocator;

    public WorkOrderManagementService(
            WorkOrderRepository workOrderRepository,
            WorkOrderStatusHistoryRepository statusHistoryRepository,
            MaintenanceRequestManagementService maintenanceRequestManagementService,
            MaintenanceRequestRepository maintenanceRequestRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            MaintenanceAccessContext maintenanceAccessContext,
            TechnicianAssignmentService technicianAssignmentService,
            @Lazy PreventiveMaintenanceScheduleService preventiveMaintenanceScheduleService,
            AuthorizationApi authorizationApi,
            WorkOrderNumberAllocator workOrderNumberAllocator) {
        this.workOrderRepository = workOrderRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.maintenanceRequestManagementService = maintenanceRequestManagementService;
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.maintenanceAccessContext = maintenanceAccessContext;
        this.technicianAssignmentService = technicianAssignmentService;
        this.preventiveMaintenanceScheduleService = preventiveMaintenanceScheduleService;
        this.authorizationApi = authorizationApi;
        this.workOrderNumberAllocator = workOrderNumberAllocator;
    }

    @Transactional(readOnly = true)
    public Page<WorkOrderEntity> search(
            String status, UUID assignedTo, UUID organizationUnitId, Pageable pageable) {
        return search(status, assignedTo, organizationUnitId, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<WorkOrderEntity> search(
            String status, UUID assignedTo, UUID organizationUnitId, String q, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        if (organizationUnitId != null) {
            assertOrgReadable(tenantId, organizationUnitId);
        }
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        if (technicianAssignmentService.restrictToAssignments(tenantId, userId)) {
            technicianAssignmentService.requireFieldUser(tenantId);
            if (assignedTo != null && !assignedTo.equals(userId)) {
                return Page.empty(pageable);
            }
            List<UUID> units = technicianAssignmentService.fieldUnits(tenantId, userId).stream()
                    .filter(unit -> organizationUnitId == null || unit.equals(organizationUnitId))
                    .toList();
            if (units.isEmpty()) {
                return Page.empty(pageable);
            }
            return workOrderRepository.assignedOrdersMatching(tenantId, userId, units, status, q, pageable)
                    .map(WorkOrderRepository.Assignment::getWorkOrder);
        }
        return workOrderRepository.search(tenantId, status, assignedTo, organizationUnitId, q, pageable);
    }

    @Transactional(readOnly = true)
    public WorkOrderEntity get(UUID workOrderId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        WorkOrderEntity entity = technicianAssignmentService.restrictToAssignments(tenantId, userId)
                ? technicianAssignmentService.requireFieldOrder(workOrderId, false)
                : workOrderRepository.findByTenantIdAndId(tenantId, workOrderId)
                        .orElseThrow(() -> new WorkOrderNotFoundException(workOrderId));
        assertOrgReadable(tenantId, entity.getOrganizationUnitId());
        return entity;
    }

    @Transactional(readOnly = true)
    public List<WorkOrderStatusHistoryEntity> statusHistory(UUID workOrderId) {
        WorkOrderEntity workOrder = get(workOrderId);
        return statusHistoryRepository.findByTenantIdAndWorkOrderIdOrderByChangedAtAsc(
                workOrder.getTenantId(), workOrder.getId());
    }

    @Transactional
    public WorkOrderEntity create(
            UUID maintenanceRequestId,
            UUID organizationUnitId,
            UUID assignedTo,
            Instant scheduledAt,
            String notes) {
        MaintenanceRequestEntity request = maintenanceRequestManagementService.get(maintenanceRequestId);
        if (MaintenanceRequestEntity.STATUS_CANCELLED.equals(request.getStatus())
                || MaintenanceRequestEntity.STATUS_RESOLVED.equals(request.getStatus())) {
            throw new IllegalStateException("Cannot create work order for closed maintenance request");
        }
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        UUID effectiveOrgUnit = organizationUnitId != null
                ? organizationUnitId
                : maintenanceRequestManagementService.resolveOrgUnitForTarget(
                        tenantId, request.getDeviceId(), request.getServiceConnectionId(), null);
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, effectiveOrgUnit)) {
            throw new InvalidOrganizationUnitException(effectiveOrgUnit);
        }
        unitAccessEvaluator.assertCanManage(userId, tenantId, effectiveOrgUnit);
        if (assignedTo != null) {
            technicianAssignmentService.assertAssignableTechnician(tenantId, assignedTo, effectiveOrgUnit);
        }

        String initialStatus = assignedTo != null
                ? WorkOrderEntity.STATUS_ASSIGNED
                : WorkOrderEntity.STATUS_SCHEDULED;
        Instant createdAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        WorkOrderEntity workOrder = new WorkOrderEntity();
        workOrder.setTenantId(tenantId);
        workOrder.setMaintenanceRequestId(maintenanceRequestId);
        workOrder.setOrganizationUnitId(effectiveOrgUnit);
        workOrder.setAssignedTo(assignedTo);
        workOrder.setScheduledAt(scheduledAt);
        workOrder.setNotes(notes);
        workOrder.setStatus(initialStatus);
        workOrder.setCreatedAt(createdAt);
        workOrder.setWorkOrderNumber(workOrderNumberAllocator.allocate(tenantId, createdAt));
        WorkOrderEntity saved = workOrderRepository.save(workOrder);
        recordStatusChange(saved, null, initialStatus, "Work order created");
        if (MaintenanceRequestEntity.STATUS_OPEN.equals(request.getStatus())) {
            request.setStatus(MaintenanceRequestEntity.STATUS_IN_PROGRESS);
            maintenanceRequestRepository.save(request);
        }
        return saved;
    }

    @Transactional
    public WorkOrderEntity assignTechnician(
            UUID workOrderId, UUID assignedTo, Instant scheduledAt, String notes) {
        WorkOrderEntity workOrder = lockForManagement(workOrderId);
        UUID tenantId = TenantContext.requireTenantId();
        technicianAssignmentService.assertAssignableTechnician(
                tenantId, assignedTo, workOrder.getOrganizationUnitId());
        String previousStatus = workOrder.getStatus();
        UUID previousAssignee = workOrder.getAssignedTo();
        workOrder.setAssignedTo(assignedTo);
        if (scheduledAt != null) {
            workOrder.setScheduledAt(scheduledAt);
        }
        if (notes != null) {
            workOrder.setNotes(notes);
        }
        if (WorkOrderEntity.STATUS_SCHEDULED.equals(previousStatus)) {
            workOrder.setStatus(WorkOrderEntity.STATUS_ASSIGNED);
        }
        WorkOrderEntity saved = workOrderRepository.saveAndFlush(workOrder);
        if (!assignedTo.equals(previousAssignee) || !previousStatus.equals(saved.getStatus())) {
            recordStatusChange(saved, previousStatus, saved.getStatus(), notes);
        }
        return saved;
    }

    @Transactional
    public WorkOrderEntity updateStatus(UUID workOrderId, String newStatus, String notes) {
        if (!ALLOWED_TRANSITIONS.contains(newStatus)) {
            throw new IllegalArgumentException("Invalid work order status: " + newStatus);
        }
        return changeStatus(lockForManagement(workOrderId), newStatus, notes);
    }

    private WorkOrderEntity lockForManagement(UUID workOrderId) {
        UUID tenantId = TenantContext.requireTenantId();
        WorkOrderEntity workOrder = workOrderRepository.findLockedByTenantIdAndId(tenantId, workOrderId)
                .orElseThrow(() -> new WorkOrderNotFoundException(workOrderId));
        assertOrgReadable(tenantId, workOrder.getOrganizationUnitId());
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, workOrder.getOrganizationUnitId());
        return workOrder;
    }

    void applyFieldAction(AssignedWorkOrderService.LockedAssignment assignment,
                          AssignedWorkOrderService.Action action, String notes) {
        WorkOrderEntity order = assignment.order();
        switch (action) {
            case START -> changeStatus(order, WorkOrderEntity.STATUS_IN_PROGRESS, notes);
            case COMPLETE -> changeStatus(order, WorkOrderEntity.STATUS_COMPLETED, notes);
            case ACCEPT, NOTE -> {
                if (action == AssignedWorkOrderService.Action.ACCEPT) {
                    order.accept();
                }
                if (notes != null) {
                    order.setNotes(notes);
                }
                order.touch();
                recordStatusChange(order, order.getStatus(), order.getStatus(), notes);
            }
        }
    }

    private WorkOrderEntity changeStatus(WorkOrderEntity workOrder, String newStatus, String notes) {
        String previous = workOrder.getStatus();
        if (previous.equals(newStatus)) {
            return workOrder;
        }
        validateTransition(previous, newStatus);
        workOrder.setStatus(newStatus);
        if (WorkOrderEntity.STATUS_COMPLETED.equals(newStatus)) {
            workOrder.setCompletedAt(Instant.now());
        }
        if (notes != null) {
            workOrder.setNotes(notes);
        }
        WorkOrderEntity saved = workOrderRepository.save(workOrder);
        recordStatusChange(saved, previous, newStatus, notes);
        if (WorkOrderEntity.STATUS_COMPLETED.equals(newStatus)
                || WorkOrderEntity.STATUS_CANCELLED.equals(newStatus)) {
            preventiveMaintenanceScheduleService.handleWorkOrderTerminalState(saved);
        }
        if (WorkOrderEntity.STATUS_COMPLETED.equals(newStatus)) {
            UUID actor = maintenanceAccessContext.requireUserId(saved.getTenantId());
            MaintenanceRequestEntity maintenanceRequest = maintenanceRequestRepository
                    .findByTenantIdAndId(saved.getTenantId(), saved.getMaintenanceRequestId())
                    .orElse(null);
            if (maintenanceRequest != null
                    && maintenanceRequest.getServiceConnectionId() == null
                    && !authorizationApi.userHasPermission(actor, saved.getTenantId(), "maintenance.workorder.manage")) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Non-customer work orders require supervisor acceptance to complete");
            }
        }
        return saved;
    }

    private void recordStatusChange(
            WorkOrderEntity workOrder, String fromStatus, String toStatus, String notes) {
        UUID userId = maintenanceAccessContext.requireUserId(workOrder.getTenantId());
        WorkOrderStatusHistoryEntity history = new WorkOrderStatusHistoryEntity();
        history.setTenantId(workOrder.getTenantId());
        history.setWorkOrderId(workOrder.getId());
        history.setFromStatus(fromStatus);
        history.setToStatus(toStatus);
        history.setChangedBy(userId);
        history.setNotes(notes);
        statusHistoryRepository.save(history);
    }

    private static void validateTransition(String from, String to) {
        if (WorkOrderEntity.STATUS_CANCELLED.equals(from) || WorkOrderEntity.STATUS_COMPLETED.equals(from)) {
            throw new InvalidWorkOrderStatusTransitionException(from, to);
        }
    }

    private void assertOrgReadable(UUID tenantId, UUID organizationUnitId) {
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidOrganizationUnitException(organizationUnitId);
        }
        unitAccessEvaluator.assertCanRead(userId, tenantId, organizationUnitId);
    }
}
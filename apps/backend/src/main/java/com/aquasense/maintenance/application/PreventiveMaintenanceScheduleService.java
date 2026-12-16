package com.aquasense.maintenance.application;

import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import com.aquasense.maintenance.infrastructure.PreventiveMaintenanceScheduleEntity;
import com.aquasense.maintenance.infrastructure.PreventiveMaintenanceScheduleRepository;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class PreventiveMaintenanceScheduleService {

    private static final String ISSUE_TYPE_PREVENTIVE = "PREVENTIVE";

    private final PreventiveMaintenanceScheduleRepository scheduleRepository;
    private final MaintenanceRequestManagementService maintenanceRequestManagementService;
    private final WorkOrderManagementService workOrderManagementService;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final MaintenanceAccessContext maintenanceAccessContext;

    public PreventiveMaintenanceScheduleService(
            PreventiveMaintenanceScheduleRepository scheduleRepository,
            MaintenanceRequestManagementService maintenanceRequestManagementService,
            WorkOrderManagementService workOrderManagementService,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            MaintenanceAccessContext maintenanceAccessContext) {
        this.scheduleRepository = scheduleRepository;
        this.maintenanceRequestManagementService = maintenanceRequestManagementService;
        this.workOrderManagementService = workOrderManagementService;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.maintenanceAccessContext = maintenanceAccessContext;
    }

    @Transactional(readOnly = true)
    public Page<PreventiveMaintenanceScheduleEntity> list(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        Page<PreventiveMaintenanceScheduleEntity> page =
                scheduleRepository.findByTenantIdOrderByNextDueAtAsc(tenantId, pageable);
        page.getContent().forEach(s -> assertOrgReadable(userId, tenantId, s.getOrganizationUnitId()));
        return page;
    }

    @Transactional(readOnly = true)
    public PreventiveMaintenanceScheduleEntity get(UUID scheduleId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        PreventiveMaintenanceScheduleEntity entity = scheduleRepository
                .findByTenantIdAndId(tenantId, scheduleId)
                .orElseThrow(() -> new PreventiveMaintenanceScheduleNotFoundException(scheduleId));
        assertOrgReadable(userId, tenantId, entity.getOrganizationUnitId());
        return entity;
    }

    @Transactional(readOnly = true)
    public List<PreventiveMaintenanceScheduleEntity> overdueReport(Instant asOf, UUID organizationUnitId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        if (organizationUnitId != null) {
            assertOrgReadable(userId, tenantId, organizationUnitId);
        }
        List<PreventiveMaintenanceScheduleEntity> rows =
                scheduleRepository.findDueOrOverdue(tenantId, asOf, organizationUnitId);
        return rows.stream()
                .filter(s -> organizationUnitId == null || canReadOrg(userId, tenantId, s.getOrganizationUnitId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PreventiveMaintenanceScheduleEntity> actionableDueTasks(Instant asOf, UUID organizationUnitId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        if (organizationUnitId != null) {
            assertOrgReadable(userId, tenantId, organizationUnitId);
        }
        List<PreventiveMaintenanceScheduleEntity> rows =
                scheduleRepository.findActionableDueTasks(tenantId, asOf, organizationUnitId);
        return rows.stream()
                .filter(s -> organizationUnitId == null || canReadOrg(userId, tenantId, s.getOrganizationUnitId()))
                .toList();
    }

    @Transactional
    public PreventiveMaintenanceScheduleEntity create(
            UUID deviceId,
            UUID serviceConnectionId,
            UUID organizationUnitId,
            String title,
            String description,
            int intervalDays,
            Instant firstDueAt) {
        if (deviceId == null && serviceConnectionId == null) {
            throw new MaintenanceTargetRequiredException();
        }
        if (intervalDays <= 0) {
            throw new IllegalArgumentException("intervalDays must be positive");
        }
        if (firstDueAt == null) {
            throw new IllegalArgumentException("firstDueAt is required");
        }
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        UUID orgUnitId = maintenanceRequestManagementService.resolveOrgUnitForTarget(
                tenantId, deviceId, serviceConnectionId, organizationUnitId);
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, orgUnitId)) {
            throw new InvalidOrganizationUnitException(orgUnitId);
        }
        unitAccessEvaluator.assertCanManage(userId, tenantId, orgUnitId);

        PreventiveMaintenanceScheduleEntity entity = new PreventiveMaintenanceScheduleEntity();
        entity.setTenantId(tenantId);
        entity.setOrganizationUnitId(orgUnitId);
        entity.setDeviceId(deviceId);
        entity.setServiceConnectionId(serviceConnectionId);
        entity.setTitle(title);
        entity.setDescription(description);
        entity.setIntervalDays(intervalDays);
        entity.setNextDueAt(firstDueAt);
        entity.setStatus(PreventiveMaintenanceScheduleEntity.STATUS_ACTIVE);
        return scheduleRepository.save(entity);
    }

    @Transactional
    public PreventiveMaintenanceScheduleEntity updateStatus(UUID scheduleId, String status) {
        if (!PreventiveMaintenanceScheduleEntity.STATUS_ACTIVE.equals(status)
                && !PreventiveMaintenanceScheduleEntity.STATUS_INACTIVE.equals(status)) {
            throw new IllegalArgumentException("Invalid schedule status: " + status);
        }
        PreventiveMaintenanceScheduleEntity schedule = get(scheduleId);
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, schedule.getOrganizationUnitId());
        if (schedule.getOpenWorkOrderId() != null
                && PreventiveMaintenanceScheduleEntity.STATUS_INACTIVE.equals(status)) {
            throw new IllegalStateException("Cannot deactivate schedule with open preventive work order");
        }
        schedule.setStatus(status);
        return scheduleRepository.save(schedule);
    }

    @Transactional
    public WorkOrderEntity generateWorkOrder(UUID scheduleId) {
        PreventiveMaintenanceScheduleEntity schedule = get(scheduleId);
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, schedule.getOrganizationUnitId());
        if (!PreventiveMaintenanceScheduleEntity.STATUS_ACTIVE.equals(schedule.getStatus())) {
            throw new IllegalStateException("Schedule is not active");
        }
        if (schedule.getOpenWorkOrderId() != null) {
            throw new PreventiveMaintenanceDueAlreadyGeneratedException(scheduleId);
        }
        Instant now = Instant.now();
        if (schedule.getNextDueAt().isAfter(now)) {
            throw new PreventiveMaintenanceNotYetDueException(scheduleId);
        }

        String requestDescription = schedule.getDescription() != null
                ? schedule.getDescription()
                : schedule.getTitle();
        MaintenanceRequestEntity request = maintenanceRequestManagementService.create(
                schedule.getDeviceId(),
                schedule.getServiceConnectionId(),
                schedule.getOrganizationUnitId(),
                ISSUE_TYPE_PREVENTIVE,
                requestDescription,
                "NORMAL");

        WorkOrderEntity workOrder = workOrderManagementService.create(
                request.getId(),
                schedule.getOrganizationUnitId(),
                null,
                schedule.getNextDueAt(),
                "Preventive maintenance: " + schedule.getTitle());

        schedule.setOpenWorkOrderId(workOrder.getId());
        scheduleRepository.save(schedule);
        return workOrder;
    }

    @Transactional
    public void handleWorkOrderTerminalState(WorkOrderEntity workOrder) {
        UUID tenantId = workOrder.getTenantId();
        scheduleRepository
                .findByTenantIdAndOpenWorkOrderId(tenantId, workOrder.getId())
                .ifPresent(schedule -> {
                    if (WorkOrderEntity.STATUS_COMPLETED.equals(workOrder.getStatus())) {
                        Instant completedAt = workOrder.getCompletedAt() != null
                                ? workOrder.getCompletedAt()
                                : Instant.now();
                        schedule.setLastCompletedAt(completedAt);
                        schedule.setNextDueAt(
                                completedAt.plus(schedule.getIntervalDays(), ChronoUnit.DAYS));
                    }
                    schedule.setOpenWorkOrderId(null);
                    scheduleRepository.save(schedule);
                });
    }

    private void assertOrgReadable(UUID userId, UUID tenantId, UUID organizationUnitId) {
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidOrganizationUnitException(organizationUnitId);
        }
        unitAccessEvaluator.assertCanRead(userId, tenantId, organizationUnitId);
    }

    private boolean canReadOrg(UUID userId, UUID tenantId, UUID organizationUnitId) {
        try {
            assertOrgReadable(userId, tenantId, organizationUnitId);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
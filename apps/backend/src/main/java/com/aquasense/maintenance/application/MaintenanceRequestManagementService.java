package com.aquasense.maintenance.application;

import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestEntity;
import com.aquasense.maintenance.infrastructure.MaintenanceRequestRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MaintenanceRequestManagementService {

    private final MaintenanceRequestRepository maintenanceRequestRepository;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final DeviceQueryApi deviceQueryApi;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final MaintenanceAccessContext maintenanceAccessContext;

    public MaintenanceRequestManagementService(
            MaintenanceRequestRepository maintenanceRequestRepository,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            DeviceQueryApi deviceQueryApi,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            MaintenanceAccessContext maintenanceAccessContext) {
        this.maintenanceRequestRepository = maintenanceRequestRepository;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.deviceQueryApi = deviceQueryApi;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.maintenanceAccessContext = maintenanceAccessContext;
    }

    @Transactional(readOnly = true)
    public Page<MaintenanceRequestEntity> search(
            String status, UUID serviceConnectionId, UUID deviceId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return maintenanceRequestRepository.search(tenantId, status, serviceConnectionId, deviceId, pageable);
    }

    @Transactional(readOnly = true)
    public MaintenanceRequestEntity get(UUID requestId) {
        UUID tenantId = TenantContext.requireTenantId();
        MaintenanceRequestEntity entity = maintenanceRequestRepository
                .findByTenantIdAndId(tenantId, requestId)
                .orElseThrow(() -> new MaintenanceRequestNotFoundException(requestId));
        assertReadAccess(entity);
        return entity;
    }

    @Transactional
    public MaintenanceRequestEntity create(
            UUID deviceId,
            UUID serviceConnectionId,
            UUID organizationUnitId,
            String issueType,
            String description,
            String priority) {
        if (deviceId == null && serviceConnectionId == null) {
            throw new MaintenanceTargetRequiredException();
        }
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        UUID orgUnitId = resolveOrgUnitForTarget(tenantId, deviceId, serviceConnectionId, organizationUnitId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, orgUnitId);

        MaintenanceRequestEntity entity = new MaintenanceRequestEntity();
        entity.setTenantId(tenantId);
        entity.setDeviceId(deviceId);
        entity.setServiceConnectionId(serviceConnectionId);
        entity.setReportedBy(userId);
        entity.setIssueType(MaintenanceIssueTypes.requireAllowed(issueType));
        entity.setDescription(description);
        entity.setPriority(priority);
        entity.setStatus(MaintenanceRequestEntity.STATUS_OPEN);
        return maintenanceRequestRepository.save(entity);
    }

    @Transactional
    public MaintenanceRequestEntity updateStatus(UUID requestId, String status) {
        MaintenanceRequestEntity entity = get(requestId);
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        UUID orgUnitId = resolveOrgUnitForTarget(
                tenantId, entity.getDeviceId(), entity.getServiceConnectionId(), null);
        unitAccessEvaluator.assertCanManage(userId, tenantId, orgUnitId);
        entity.setStatus(status);
        return maintenanceRequestRepository.save(entity);
    }

    UUID resolveOrgUnitForTarget(
            UUID tenantId, UUID deviceId, UUID serviceConnectionId, UUID organizationUnitId) {
        if (serviceConnectionId != null) {
            return serviceConnectionQueryApi
                    .findConnection(tenantId, serviceConnectionId)
                    .orElseThrow(() -> new UnknownMaintenanceTargetException(
                            "Service connection not found: " + serviceConnectionId))
                    .organizationUnitId();
        }
        deviceQueryApi
                .findById(tenantId, deviceId)
                .orElseThrow(() -> new UnknownMaintenanceTargetException("Device not found: " + deviceId));
        if (organizationUnitId == null) {
            throw new UnknownMaintenanceTargetException(
                    "organizationUnitId is required for device-only maintenance requests");
        }
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidOrganizationUnitException(organizationUnitId);
        }
        return organizationUnitId;
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> connectionNumbers(Collection<MaintenanceRequestEntity> requests) {
        UUID tenantId = TenantContext.requireTenantId();
        List<UUID> ids = requests.stream()
                .map(MaintenanceRequestEntity::getServiceConnectionId)
                .filter(id -> id != null)
                .distinct()
                .toList();
        return ids.isEmpty() ? Map.of() : serviceConnectionQueryApi.connectionNumbers(tenantId, ids);
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> deviceSerials(Collection<MaintenanceRequestEntity> requests) {
        UUID tenantId = TenantContext.requireTenantId();
        return requests.stream()
                .map(MaintenanceRequestEntity::getDeviceId)
                .filter(id -> id != null)
                .distinct()
                .collect(Collectors.toMap(
                        id -> id,
                        id -> deviceQueryApi.findSerialByDeviceId(tenantId, id)
                                .map(DeviceQueryApi.DeviceSerialRef::serialNumber)
                                .orElse(""),
                        (a, b) -> a));
    }

    private void assertReadAccess(MaintenanceRequestEntity entity) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = maintenanceAccessContext.requireUserId(tenantId);
        UUID orgUnitId = resolveOrgUnitForTarget(
                tenantId, entity.getDeviceId(), entity.getServiceConnectionId(), null);
        unitAccessEvaluator.assertCanRead(userId, tenantId, orgUnitId);
    }
}
package com.aquasense.maintenance.application;

import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.identity.api.IdentityUserQueryApi;
import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.maintenance.infrastructure.WorkOrderEntity;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class TechnicianAssignmentService {

    static final String PERMISSION_WORK_ORDER_READ = "maintenance.workorder.read";
    static final String PERMISSION_FIELD = "maintenance.workorder.field";

    private final TenantMembershipApi tenantMembershipApi;
    private final UserIdentityApi userIdentityApi;
    private final AuthorizationApi authorizationApi;
    private final IdentityUserQueryApi identityUserQueryApi;
    private final WorkOrderRepository workOrderRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;

    public TechnicianAssignmentService(
            TenantMembershipApi tenantMembershipApi,
            UserIdentityApi userIdentityApi,
            AuthorizationApi authorizationApi,
            IdentityUserQueryApi identityUserQueryApi,
            WorkOrderRepository workOrderRepository,
            OrganizationHierarchyApi organizationHierarchyApi) {
        this.tenantMembershipApi = tenantMembershipApi;
        this.userIdentityApi = userIdentityApi;
        this.authorizationApi = authorizationApi;
        this.identityUserQueryApi = identityUserQueryApi;
        this.workOrderRepository = workOrderRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
    }

    UUID requireFieldUser(UUID tenantId) {
        UUID userId = userIdentityApi.resolveUserIdFromAuthentication(
                        SecurityContextHolder.getContext().getAuthentication())
                .orElseThrow(() -> new UnauthorizedTechnicianAssignmentException("User profile required"));
        var permissions = authorizationApi.resolvePermissionCodes(userId, tenantId);
        if (!tenantMembershipApi.hasActiveMembership(userId, tenantId)
                || !permissions.contains(PERMISSION_WORK_ORDER_READ) || !permissions.contains(PERMISSION_FIELD)) {
            throw new UnauthorizedTechnicianAssignmentException("Field participation not authorized");
        }
        return userId;
    }

    // A technician's required read permission also matches the ERP endpoints. It must not
    // provide an alternate route to other technicians' orders, history or photos.
    boolean restrictToAssignments(UUID tenantId, UUID userId) {
        var permissions = authorizationApi.resolvePermissionCodes(userId, tenantId);
        return permissions.contains(PERMISSION_FIELD) && !permissions.contains("maintenance.workorder.manage");
    }

    List<UUID> fieldUnits(UUID tenantId, UUID userId) {
        return workOrderRepository.activeAssignedUnits(tenantId, userId).stream()
                .filter(unit -> authorizationApi.userHasPermissionForOrganizationUnit(
                        userId, tenantId, PERMISSION_WORK_ORDER_READ, unit))
                .filter(unit -> authorizationApi.userHasPermissionForOrganizationUnit(
                        userId, tenantId, PERMISSION_FIELD, unit))
                .toList();
    }

    WorkOrderEntity requireFieldOrder(UUID workOrderId, boolean lock) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = requireFieldUser(tenantId);
        var order = (lock
                ? workOrderRepository.findLockedByTenantIdAndIdAndAssignedTo(tenantId, workOrderId, userId)
                : workOrderRepository.findByTenantIdAndIdAndAssignedTo(tenantId, workOrderId, userId))
                .orElseThrow(() -> new WorkOrderNotFoundException(workOrderId));
        UUID unit = order.getOrganizationUnitId();
        assertAssignableTechnician(tenantId, userId, unit);
        if (!workOrderRepository.activeAssignedUnits(tenantId, userId).contains(unit)
                || !authorizationApi.userHasPermissionForOrganizationUnit(userId, tenantId, PERMISSION_FIELD, unit)) {
            throw new UnauthorizedTechnicianAssignmentException("Field access denied for this organization unit");
        }
        return order;
    }

    @Transactional(readOnly = true)
    public void assertAssignableTechnician(UUID tenantId, UUID assigneeUserId, UUID organizationUnitId) {
        if (!tenantMembershipApi.hasActiveMembership(assigneeUserId, tenantId)) {
            throw new UnauthorizedTechnicianAssignmentException("User is not an active member of this tenant");
        }
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidOrganizationUnitException(organizationUnitId);
        }
        if (!authorizationApi.userHasPermissionForOrganizationUnit(
                assigneeUserId, tenantId, PERMISSION_WORK_ORDER_READ, organizationUnitId)) {
            throw new UnauthorizedTechnicianAssignmentException(
                    "Technician lacks maintenance work order access for the organization unit");
        }
    }

    @Transactional(readOnly = true)
    public List<AssignableTechnicianView> listAssignableTechnicians(UUID organizationUnitId) {
        UUID tenantId = TenantContext.requireTenantId();
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidOrganizationUnitException(organizationUnitId);
        }
        List<UUID> candidateIds = authorizationApi.listUserIdsWithPermissionForOrganizationUnit(
                tenantId, PERMISSION_WORK_ORDER_READ, organizationUnitId);
        List<UUID> activeMembers = tenantMembershipApi.listActiveMemberUserIds(tenantId);
        List<UUID> filtered =
                candidateIds.stream().filter(activeMembers::contains).distinct().toList();
        List<IdentityUserQueryApi.UserSummary> summaries = identityUserQueryApi.summarizeUsers(filtered);
        return summaries.stream()
                .map(summary -> new AssignableTechnicianView(
                        summary.id(),
                        summary.fullName(),
                        summary.email(),
                        workOrderRepository.countOpenAssignments(tenantId, summary.id())))
                .sorted(Comparator.comparing(AssignableTechnicianView::fullName, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    public record AssignableTechnicianView(
            UUID userId, String fullName, String email, long openWorkOrderCount) {}
}
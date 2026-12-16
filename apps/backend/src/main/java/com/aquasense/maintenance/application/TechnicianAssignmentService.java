package com.aquasense.maintenance.application;

import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.identity.api.IdentityUserQueryApi;
import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.maintenance.infrastructure.WorkOrderRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class TechnicianAssignmentService {

    static final String PERMISSION_WORK_ORDER_READ = "maintenance.workorder.read";

    private final TenantMembershipApi tenantMembershipApi;
    private final AuthorizationApi authorizationApi;
    private final IdentityUserQueryApi identityUserQueryApi;
    private final WorkOrderRepository workOrderRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;

    public TechnicianAssignmentService(
            TenantMembershipApi tenantMembershipApi,
            AuthorizationApi authorizationApi,
            IdentityUserQueryApi identityUserQueryApi,
            WorkOrderRepository workOrderRepository,
            OrganizationHierarchyApi organizationHierarchyApi) {
        this.tenantMembershipApi = tenantMembershipApi;
        this.authorizationApi = authorizationApi;
        this.identityUserQueryApi = identityUserQueryApi;
        this.workOrderRepository = workOrderRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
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
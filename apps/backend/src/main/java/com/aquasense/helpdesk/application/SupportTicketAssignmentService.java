package com.aquasense.helpdesk.application;

import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class SupportTicketAssignmentService {

    static final String PERMISSION_TICKET_READ = "support.ticket.read";

    private final TenantMembershipApi tenantMembershipApi;
    private final AuthorizationApi authorizationApi;
    private final OrganizationHierarchyApi organizationHierarchyApi;

    public SupportTicketAssignmentService(
            TenantMembershipApi tenantMembershipApi,
            AuthorizationApi authorizationApi,
            OrganizationHierarchyApi organizationHierarchyApi) {
        this.tenantMembershipApi = tenantMembershipApi;
        this.authorizationApi = authorizationApi;
        this.organizationHierarchyApi = organizationHierarchyApi;
    }

    @Transactional(readOnly = true)
    public void assertAssignableAgent(UUID tenantId, UUID assigneeUserId, UUID organizationUnitId) {
        if (!tenantMembershipApi.hasActiveMembership(assigneeUserId, tenantId)) {
            throw new UnauthorizedSupportTicketAssignmentException("User is not an active member of this tenant");
        }
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidSupportTicketTargetException("Organization unit not found in tenant");
        }
        if (!authorizationApi.userHasPermissionForOrganizationUnit(
                assigneeUserId, tenantId, PERMISSION_TICKET_READ, organizationUnitId)) {
            throw new UnauthorizedSupportTicketAssignmentException(
                    "Agent lacks support ticket access for the organization unit");
        }
    }
}
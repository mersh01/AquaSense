package com.aquasense.fieldwork.application;

import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.customer.api.CustomerUserLinkQueryApi;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.fieldwork.infrastructure.FieldReview;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.maintenance.api.WorkReviewApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Component
class FieldAccess {
    private final UserIdentityApi users;
    private final AuthorizationApi permissions;
    private final OrganizationUnitAccessEvaluator units;
    private final CustomerUserLinkQueryApi links;
    private final ServiceConnectionQueryApi connections;

    FieldAccess(UserIdentityApi users, AuthorizationApi permissions, OrganizationUnitAccessEvaluator units,
                CustomerUserLinkQueryApi links, ServiceConnectionQueryApi connections) {
        this.users = users;
        this.permissions = permissions;
        this.units = units;
        this.links = links;
        this.connections = connections;
    }

    UUID tenant() { return TenantContext.requireTenantId(); }

    UUID actor() {
        return users.resolveUserIdFromAuthentication(SecurityContextHolder.getContext().getAuthentication())
                .orElseThrow(FieldAccess::denied);
    }

    UUID customer() {
        return links.findActiveCustomerIdForUser(tenant(), actor()).orElseThrow(FieldAccess::denied);
    }

    void requireAssigned(WorkReviewApi.Snapshot task) {
        if (!actor().equals(task.assignee())) throw missing();
        requirePermissions(task.organizationUnitId(), "maintenance.workorder.field", "maintenance.workorder.read");
    }

    void requireManager(UUID org) {
        requirePermissions(org, "maintenance.workorder.manage");
        units.assertCanManage(actor(), tenant(), org);
    }

    void requirePermissions(UUID org, String... codes) {
        UUID user = actor();
        for (String code : codes) {
            if (!permissions.userHasPermissionForOrganizationUnit(user, tenant(), code, org)) throw denied();
        }
    }

    UUID lockOwner(UUID connectionId, UUID org) {
        if (connectionId == null) throw conflict();
        var connection = connections.lockConnection(tenant(), connectionId).orElseThrow(FieldAccess::missing);
        if (!org.equals(connection.organizationUnitId())) throw conflict();
        return connection.customerId();
    }

    void requireCurrent(FieldReview review, WorkReviewApi.Snapshot order) {
        if (!review.technicianId().equals(order.assignee())
                || !review.organizationUnitId().equals(order.organizationUnitId())
                || !review.serviceConnectionId().equals(order.serviceConnectionId())
                || !review.issueType().equals(order.issueType())
                || !review.workRevision().equals(order.revision())
                || !"IN_PROGRESS".equals(order.status()) || !"IN_PROGRESS".equals(order.requestStatus())
                || !review.customerId().equals(lockOwner(order.serviceConnectionId(), order.organizationUnitId()))) {
            throw conflict();
        }
    }

    static AccessDeniedException denied() {
        return new AccessDeniedException("Field operation is not authorized");
    }

    static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found");
    }

    static ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Field work changed or is no longer eligible");
    }
}

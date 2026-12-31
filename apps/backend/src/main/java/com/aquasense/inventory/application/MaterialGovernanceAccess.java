package com.aquasense.inventory.application;

import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.inventory.infrastructure.MaterialRequestEntity;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.security.Roles;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
class MaterialGovernanceAccess {

    enum VisibilityScope {
        PARTICIPANT,
        ORGANIZATION,
        TENANT
    }

    private final AuthorizationApi authorizationApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final boolean devTenantAuthorityGrantsTenantWideVisibility;

    MaterialGovernanceAccess(
            AuthorizationApi authorizationApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            OrganizationHierarchyApi organizationHierarchyApi,
            @Value("${aquasense.security.dev-users.enabled:false}") boolean devUsersEnabled) {
        this.authorizationApi = authorizationApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.devTenantAuthorityGrantsTenantWideVisibility = devUsersEnabled;
    }

    VisibilityScope visibilityScope(UUID userId, UUID tenantId) {
        if (hasDevTenantBypass(tenantId)) {
            return VisibilityScope.TENANT;
        }
        if (authorizationApi.userHasPermission(userId, tenantId, "inventory.material.handover")
                || authorizationApi.userHasPermission(userId, tenantId, "inventory.movement.manage")
                || authorizationApi.userHasPermission(userId, tenantId, "role.manage")) {
            return VisibilityScope.TENANT;
        }
        if (authorizationApi.userHasPermission(userId, tenantId, "inventory.material.approve")) {
            return VisibilityScope.ORGANIZATION;
        }
        return VisibilityScope.PARTICIPANT;
    }

    List<UUID> readableOrganizationUnits(UUID userId, UUID tenantId) {
        List<UUID> allUnits = organizationHierarchyApi.listAllUnitIdsInTenant(tenantId);
        return unitAccessEvaluator.filterReadableUnits(userId, tenantId, allUnits);
    }

    void assertCanView(UUID userId, UUID tenantId, MaterialRequestEntity request) {
        if (hasDevTenantBypass(tenantId)) {
            return;
        }
        switch (visibilityScope(userId, tenantId)) {
            case TENANT -> {}
            case PARTICIPANT -> {
                if (!userId.equals(request.getRequesterUserId()) && !userId.equals(request.getRecipientUserId())) {
                    throw new MaterialRequestNotFoundException(request.getId());
                }
            }
            case ORGANIZATION -> {
                if (userId.equals(request.getRequesterUserId()) || userId.equals(request.getRecipientUserId())) {
                    return;
                }
                unitAccessEvaluator.assertCanRead(userId, tenantId, request.getOrganizationUnitId());
            }
        }
    }

    void assertCanSubmit(UUID requesterUserId, UUID recipientUserId, UUID tenantId) {
        if (!requesterUserId.equals(recipientUserId)) {
            throw new MaterialRequestSeparationOfDutiesException(
                    "Material can only be requested for yourself. Transfer held material afterwards if another person needs it.");
        }
    }

    private boolean hasDevTenantBypass(UUID tenantId) {
        if (!devTenantAuthorityGrantsTenantWideVisibility) {
            return false;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        String expected = Roles.tenantAuthority(tenantId);
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (expected.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    void assertApproverSeparation(UUID deciderUserId, MaterialRequestEntity request) {
        if (request.getRequesterUserId().equals(deciderUserId)) {
            throw new MaterialRequestSelfApprovalException();
        }
        if (request.getRecipientUserId().equals(deciderUserId)) {
            throw new MaterialRequestSeparationOfDutiesException(
                    "Material request cannot be approved by the designated recipient");
        }
    }
}
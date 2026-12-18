package com.aquasense.organization.security;

import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.platform.api.TenantStatus;
import com.aquasense.shared.security.Roles;
import com.aquasense.shared.security.SuspendedTenantRecoveryAccess;
import com.aquasense.shared.security.TenantAccessVerifier;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class OrganizationTenantAccessVerifier implements TenantAccessVerifier {

    private final TenantQueryApi tenantQueryApi;
    private final TenantMembershipApi tenantMembershipApi;
    private final UserIdentityApi userIdentityApi;
    private final TenantDatabaseSynchronization tenantDatabaseSynchronization;

    public OrganizationTenantAccessVerifier(
            TenantQueryApi tenantQueryApi,
            TenantMembershipApi tenantMembershipApi,
            UserIdentityApi userIdentityApi,
            TenantDatabaseSynchronization tenantDatabaseSynchronization) {
        this.tenantQueryApi = tenantQueryApi;
        this.tenantMembershipApi = tenantMembershipApi;
        this.userIdentityApi = userIdentityApi;
        this.tenantDatabaseSynchronization = tenantDatabaseSynchronization;
    }

    @Override
    public void verifyTenantAccess(UUID tenantId, String requestPath, String httpMethod) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required");
        }
        Optional<UUID> userId = userIdentityApi.resolveUserIdFromAuthentication(authentication);
        tenantDatabaseSynchronization.setLocalTenant(tenantId);
        userId.ifPresent(tenantDatabaseSynchronization::setLocalUser);
        boolean platformOperator = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(Roles.PLATFORM_OPERATOR));
        String expected = Roles.tenantAuthority(tenantId);
        boolean authorityMember = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(expected));
        boolean membershipGranted =
                userId.isPresent() && tenantMembershipApi.hasActiveMembership(userId.get(), tenantId);
        if (platformOperator && !membershipGranted) {
            throw new AccessDeniedException("Platform operators cannot access tenant business data");
        }
        if (!authorityMember && !membershipGranted) {
            throw new AccessDeniedException("No access to requested tenant");
        }
        TenantStatus status = tenantQueryApi.getStatus(tenantId);
        if (status == TenantStatus.ACTIVE) {
            return;
        }
        if (status == TenantStatus.SUSPENDED
                && SuspendedTenantRecoveryAccess.isPermitted(requestPath, httpMethod)) {
            return;
        }
        throw new AccessDeniedException("Tenant is not active");
    }
}
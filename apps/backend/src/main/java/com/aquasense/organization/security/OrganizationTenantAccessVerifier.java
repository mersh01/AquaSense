package com.aquasense.organization.security;

import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.platform.api.TenantStatus;
import com.aquasense.shared.security.Roles;
import com.aquasense.shared.security.SuspendedTenantRecoveryAccess;
import com.aquasense.shared.security.TenantAccessVerifier;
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

    public OrganizationTenantAccessVerifier(
            TenantQueryApi tenantQueryApi,
            TenantMembershipApi tenantMembershipApi,
            UserIdentityApi userIdentityApi) {
        this.tenantQueryApi = tenantQueryApi;
        this.tenantMembershipApi = tenantMembershipApi;
        this.userIdentityApi = userIdentityApi;
    }

    @Override
    public void verifyTenantAccess(UUID tenantId, String requestPath, String httpMethod) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required");
        }
        if (authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(Roles.PLATFORM_OPERATOR))) {
            throw new AccessDeniedException("Platform operators cannot access tenant business data");
        }
        String expected = Roles.tenantAuthority(tenantId);
        boolean authorityMember = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(expected));
        boolean membershipGranted = false;
        if (!authorityMember) {
            Optional<UUID> userId =
                    userIdentityApi.resolveUserIdFromAuthenticationPrincipal(authentication.getName());
            membershipGranted =
                    userId.isPresent() && tenantMembershipApi.hasActiveMembership(userId.get(), tenantId);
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
package com.aquasense.organization.application;

import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.shared.security.Roles;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class OrganizationRequestContext {

  static final UUID DEV_TENANT_ACCESS_USER_PLACEHOLDER =
          UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final UserIdentityApi userIdentityApi;

    public OrganizationRequestContext(UserIdentityApi userIdentityApi) {
        this.userIdentityApi = userIdentityApi;
    }

    public UUID requireUserIdForOrganizationAccess(UUID tenantId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Authentication required");
        }
        Optional<UUID> resolved =
                userIdentityApi.resolveUserIdFromAuthenticationPrincipal(authentication.getName());
        if (resolved.isPresent()) {
            return resolved.get();
        }
        if (hasDevTenantAuthority(authentication, tenantId)) {
            return DEV_TENANT_ACCESS_USER_PLACEHOLDER;
        }
        throw new IllegalStateException("Authenticated user profile required");
    }

    private static boolean hasDevTenantAuthority(Authentication authentication, UUID tenantId) {
        String expected = Roles.tenantAuthority(tenantId);
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (expected.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
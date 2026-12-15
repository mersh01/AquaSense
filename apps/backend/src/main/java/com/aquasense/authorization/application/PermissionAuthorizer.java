package com.aquasense.authorization.application;

import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.shared.security.Roles;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component("permissionAuthorizer")
public class PermissionAuthorizer {

    private final AuthorizationService authorizationService;
    private final UserIdentityApi userIdentityApi;
    private final boolean devTenantAuthorityGrantsPermissions;

    public PermissionAuthorizer(
            AuthorizationService authorizationService,
            UserIdentityApi userIdentityApi,
            @Value("${aquasense.security.dev-users.enabled:false}") boolean devUsersEnabled) {
        this.authorizationService = authorizationService;
        this.userIdentityApi = userIdentityApi;
        this.devTenantAuthorityGrantsPermissions = devUsersEnabled;
    }

    public boolean hasTenantPermission(String permissionCode) {
        Optional<UUID> tenantId = TenantContext.getTenantId();
        if (tenantId.isEmpty()) {
            return false;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        if (devTenantAuthorityGrantsPermissions && hasDevTenantAuthority(authentication, tenantId.get())) {
            return true;
        }
        Optional<UUID> userId = userIdentityApi.resolveUserIdFromAuthenticationPrincipal(authentication.getName());
        return userId.filter(id -> authorizationService.userHasPermission(id, tenantId.get(), permissionCode))
                .isPresent();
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
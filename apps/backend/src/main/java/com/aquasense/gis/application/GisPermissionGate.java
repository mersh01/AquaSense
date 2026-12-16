package com.aquasense.gis.application;

import com.aquasense.authorization.api.AuthorizationApi;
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

@Component
class GisPermissionGate {

    private final AuthorizationApi authorizationApi;
    private final UserIdentityApi userIdentityApi;
    private final boolean devTenantAuthorityGrantsPermissions;

    GisPermissionGate(
            AuthorizationApi authorizationApi,
            UserIdentityApi userIdentityApi,
            @Value("${aquasense.security.dev-users.enabled:false}") boolean devUsersEnabled) {
        this.authorizationApi = authorizationApi;
        this.userIdentityApi = userIdentityApi;
        this.devTenantAuthorityGrantsPermissions = devUsersEnabled;
    }

    boolean currentPrincipalMayManageGisAssets() {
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
        return userIdentityApi
                .resolveUserIdFromAuthenticationPrincipal(authentication.getName())
                .filter(userId -> authorizationApi.userHasPermission(userId, tenantId.get(), "gis.asset.manage"))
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
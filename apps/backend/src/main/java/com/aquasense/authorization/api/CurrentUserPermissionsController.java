package com.aquasense.authorization.api;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users/me")
public class CurrentUserPermissionsController {

    private final AuthorizationService authorizationService;
    private final UserIdentityApi userIdentityApi;

    public CurrentUserPermissionsController(AuthorizationService authorizationService, UserIdentityApi userIdentityApi) {
        this.authorizationService = authorizationService;
        this.userIdentityApi = userIdentityApi;
    }

    @GetMapping("/permissions")
    CurrentUserPermissionsResponse permissions(org.springframework.security.core.Authentication authentication) {
        UUID tenantId = TenantContext.getTenantId().orElseThrow(() -> new IllegalStateException("Tenant context required"));
        UUID userId = userIdentityApi
                .resolveUserIdFromAuthenticationPrincipal(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("Authenticated user profile required"));
        List<String> codes =
                authorizationService.resolvePermissionCodes(userId, tenantId).stream().sorted().toList();
        return new CurrentUserPermissionsResponse(tenantId, codes);
    }

    public record CurrentUserPermissionsResponse(UUID tenantId, List<String> permissionCodes) {
    }
}
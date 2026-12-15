package com.aquasense.authorization.api;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.authorization.infrastructure.RoleEntity;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/roles")
public class RoleController {

    private final AuthorizationService authorizationService;
    private final UserIdentityApi userIdentityApi;

    public RoleController(AuthorizationService authorizationService, UserIdentityApi userIdentityApi) {
        this.authorizationService = authorizationService;
        this.userIdentityApi = userIdentityApi;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('role.read')")
    List<RoleResponse> list() {
        UUID tenantId = requireTenantId();
        return authorizationService.listTenantRoles(tenantId).stream()
                .map(RoleResponse::from)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('role.manage')")
    RoleResponse create(@Valid @RequestBody CreateRoleRequest request) {
        UUID tenantId = requireTenantId();
        RoleEntity created = authorizationService.createCustomRole(
                tenantId, request.name(), request.code(), request.description());
        return RoleResponse.from(created);
    }

    @GetMapping("/{roleId}/permissions")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('role.read')")
    List<String> listPermissions(@PathVariable UUID roleId) {
        UUID tenantId = requireTenantId();
        return authorizationService.listRolePermissionCodes(tenantId, roleId);
    }

    @PutMapping("/{roleId}/permissions")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('role.manage')")
    void replacePermissions(@PathVariable UUID roleId, @Valid @RequestBody ReplaceRolePermissionsRequest request) {
        UUID tenantId = requireTenantId();
        UUID actingUserId = resolveCurrentUserId();
        authorizationService.replaceRolePermissions(tenantId, roleId, request.permissionCodes(), actingUserId);
    }

    private static UUID requireTenantId() {
        return TenantContext.getTenantId().orElseThrow(() -> new IllegalStateException("Tenant context required"));
    }

    private UUID resolveCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return userIdentityApi
                .resolveUserIdFromAuthenticationPrincipal(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("Authenticated user profile required"));
    }

    public record CreateRoleRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 100) String code,
            @Size(max = 500) String description
    ) {
    }

    public record ReplaceRolePermissionsRequest(@NotEmpty List<String> permissionCodes) {
    }

    public record RoleResponse(UUID id, String name, String code, String description, String status) {
        static RoleResponse from(RoleEntity entity) {
            return new RoleResponse(
                    entity.getId(), entity.getName(), entity.getCode(), entity.getDescription(), entity.getStatus());
        }
    }
}
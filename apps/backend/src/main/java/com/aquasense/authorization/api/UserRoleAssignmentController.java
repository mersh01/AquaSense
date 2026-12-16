package com.aquasense.authorization.api;

import com.aquasense.authorization.application.AuthorizationService;
import com.aquasense.authorization.domain.RoleAccessScope;
import com.aquasense.authorization.infrastructure.UserRoleEntity;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.shared.tenant.TenantContext;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/user-roles")
public class UserRoleAssignmentController {

    private final AuthorizationService authorizationService;
    private final UserIdentityApi userIdentityApi;

    public UserRoleAssignmentController(AuthorizationService authorizationService, UserIdentityApi userIdentityApi) {
        this.authorizationService = authorizationService;
        this.userIdentityApi = userIdentityApi;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('role.manage')")
    UserRoleAssignmentResponse assign(@RequestBody AssignUserRoleRequest request) {
        UUID tenantId = TenantContext.getTenantId().orElseThrow(() -> new IllegalStateException("Tenant context required"));
        UUID assignedBy = resolveCurrentUserId();
        String accessScope = request.accessScope() != null ? request.accessScope() : RoleAccessScope.TENANT;
        UserRoleEntity saved = authorizationService.assignRole(
                tenantId,
                request.userId(),
                request.roleId(),
                accessScope,
                request.organizationUnitId(),
                request.validFrom(),
                request.validUntil(),
                request.resourceType(),
                request.resourceId(),
                assignedBy);
        return new UserRoleAssignmentResponse(saved.getId(), saved.getUserId(), saved.getRoleId());
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('role.read')")
    List<UserRoleAssignmentSummary> list(@RequestParam(required = false) UUID userId) {
        UUID tenantId = TenantContext.getTenantId().orElseThrow(() -> new IllegalStateException("Tenant context required"));
        return authorizationService.listRoleAssignments(tenantId, userId).stream()
                .map(UserRoleAssignmentSummary::from)
                .toList();
    }

    @DeleteMapping("/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('role.manage')")
    void revoke(@PathVariable UUID assignmentId) {
        UUID tenantId = TenantContext.getTenantId().orElseThrow(() -> new IllegalStateException("Tenant context required"));
        authorizationService.revokeRoleAssignment(tenantId, assignmentId);
    }

    private UUID resolveCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return userIdentityApi
                .resolveUserIdFromAuthenticationPrincipal(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("Authenticated user profile required"));
    }

    public record AssignUserRoleRequest(
            @NotNull UUID userId,
            @NotNull UUID roleId,
            String accessScope,
            UUID organizationUnitId,
            Instant validFrom,
            Instant validUntil,
            String resourceType,
            UUID resourceId) {
    }

    public record UserRoleAssignmentResponse(UUID id, UUID userId, UUID roleId) {
    }

    public record UserRoleAssignmentSummary(
            UUID id,
            UUID userId,
            UUID roleId,
            String accessScope,
            UUID organizationUnitId,
            Instant validFrom,
            Instant validUntil) {
        static UserRoleAssignmentSummary from(UserRoleEntity e) {
            return new UserRoleAssignmentSummary(
                    e.getId(),
                    e.getUserId(),
                    e.getRoleId(),
                    e.getAccessScope(),
                    e.getOrganizationUnitId(),
                    e.getValidFrom(),
                    e.getValidUntil());
        }
    }
}
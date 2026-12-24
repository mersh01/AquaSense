package com.aquasense.onboarding.api;

import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.onboarding.application.StaffInvitationService;
import com.aquasense.shared.tenant.TenantContext;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/staff-invitations")
public class StaffInvitationController {

    private final StaffInvitationService staffInvitations;
    private final UserIdentityApi userIdentity;

    public StaffInvitationController(StaffInvitationService staffInvitations, UserIdentityApi userIdentity) {
        this.staffInvitations = staffInvitations;
        this.userIdentity = userIdentity;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('identity.staff.invite')")
    List<StaffInvitationService.InvitationSummary> list() {
        UUID tenantId = requireTenant();
        return staffInvitations.listInvitations(tenantId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('identity.staff.invite')")
    StaffInvitationService.CreatedInvitation invite(@RequestBody InviteRequest body) {
        UUID tenantId = requireTenant();
        UUID actor = requireUserId();
        return staffInvitations.invite(
                tenantId,
                actor,
                body.inviteeName(),
                body.phone(),
                body.organizationUnitId(),
                body.roleId(),
                body.accessScope());
    }

    @PostMapping("/{invitationId}/resend")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('identity.staff.invite')")
    StaffInvitationService.CreatedInvitation resend(@PathVariable UUID invitationId) {
        UUID tenantId = requireTenant();
        UUID actor = requireUserId();
        return staffInvitations.resend(tenantId, actor, invitationId);
    }

    @PostMapping("/{invitationId}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('identity.staff.manage')")
    void revoke(@PathVariable UUID invitationId) {
        UUID tenantId = requireTenant();
        UUID actor = requireUserId();
        staffInvitations.revoke(tenantId, actor, invitationId);
    }

    private UUID requireTenant() {
        return TenantContext.getTenantId().orElseThrow(() -> new IllegalStateException("Tenant context required"));
    }

    private UUID requireUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return userIdentity
                .resolveUserIdFromAuthentication(authentication)
                .orElseThrow(() -> new IllegalStateException("Authenticated user profile required"));
    }

    public record InviteRequest(
            @NotBlank String inviteeName,
            @NotBlank String phone,
            @NotNull UUID organizationUnitId,
            @NotNull UUID roleId,
            @NotBlank String accessScope) {}
}
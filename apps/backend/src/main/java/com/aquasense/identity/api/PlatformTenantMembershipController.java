package com.aquasense.identity.api;

import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.identity.infrastructure.TenantMembershipEntity;
import com.aquasense.identity.infrastructure.UserEntity;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/v1/platform/tenants/{tenantId}/memberships")
@PreAuthorize("hasRole('PLATFORM_OPERATOR')")
public class PlatformTenantMembershipController {

    private final TenantMembershipService membershipService;
    private final UserIdentityService userIdentityService;
    private final IdentityUserQueryApi identityUserQueryApi;

    public PlatformTenantMembershipController(
            TenantMembershipService membershipService,
            UserIdentityService userIdentityService,
            IdentityUserQueryApi identityUserQueryApi) {
        this.membershipService = membershipService;
        this.userIdentityService = userIdentityService;
        this.identityUserQueryApi = identityUserQueryApi;
    }

    @GetMapping
    List<IdentityUserQueryApi.UserSummary> list(@PathVariable UUID tenantId) {
        return identityUserQueryApi.summarizeUsers(membershipService.listActiveMemberUserIds(tenantId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    MembershipResponse grant(@PathVariable UUID tenantId, @Valid @RequestBody GrantMembershipRequest request) {
        UserEntity user;
        if (request.userId() != null) {
            user = userIdentityService.getById(request.userId());
        } else if (request.identityProviderId() != null && !request.identityProviderId().isBlank()) {
            user = userIdentityService.findOrCreate(
                    request.identityProviderId(), request.email(), request.fullName());
        } else {
            throw new IllegalArgumentException("userId or identityProviderId is required");
        }
        TenantMembershipEntity membership =
                membershipService.grantMembership(tenantId, user.getId(), request.initialRoleCode());
        return MembershipResponse.from(membership, user);
    }

    @DeleteMapping("/{userId}")
    MembershipResponse revoke(@PathVariable UUID tenantId, @PathVariable UUID userId) {
        UserEntity user = userIdentityService.getById(userId);
        TenantMembershipEntity membership = membershipService.revokeMembership(tenantId, userId);
        return MembershipResponse.from(membership, user);
    }

    public record GrantMembershipRequest(
            UUID userId, String identityProviderId, String email, String fullName, String initialRoleCode) {
    }

    public record MembershipResponse(UUID id, UUID tenantId, UUID userId, String status) {
        static MembershipResponse from(TenantMembershipEntity entity, UserEntity user) {
            return new MembershipResponse(entity.getId(), entity.getTenantId(), user.getId(), entity.getStatus());
        }
    }
}
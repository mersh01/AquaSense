package com.aquasense.identity.api;

import com.aquasense.identity.application.TenantMembershipService;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenant/members")
public class TenantMemberController {

    private final TenantMembershipService membershipService;
    private final IdentityUserQueryApi identityUserQueryApi;

    public TenantMemberController(
            TenantMembershipService membershipService, IdentityUserQueryApi identityUserQueryApi) {
        this.membershipService = membershipService;
        this.identityUserQueryApi = identityUserQueryApi;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('role.read')")
    List<IdentityUserQueryApi.UserSummary> listActiveMembers() {
        UUID tenantId = TenantContext.requireTenantId();
        List<UUID> userIds = membershipService.listActiveMemberUserIds(tenantId);
        return identityUserQueryApi.summarizeUsers(userIds);
    }
}

package com.aquasense.identity.api;

import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.identity.application.UserTenantMembershipQueryService;
import com.aquasense.identity.infrastructure.UserEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users/me")
public class CurrentUserTenantsController {

    private final UserIdentityService userIdentityService;
    private final UserTenantMembershipQueryService membershipQueryService;

    public CurrentUserTenantsController(
            UserIdentityService userIdentityService, UserTenantMembershipQueryService membershipQueryService) {
        this.userIdentityService = userIdentityService;
        this.membershipQueryService = membershipQueryService;
    }

    @GetMapping("/tenants")
    List<TenantMembershipResponse> tenants() {
        UserEntity user = resolveCurrentUser();
        return membershipQueryService.listActiveMemberships(user.getId()).stream()
                .map(TenantMembershipResponse::from)
                .toList();
    }

    private UserEntity resolveCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Authentication required");
        }
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            return userIdentityService.syncFromJwt(jwt);
        }
        return userIdentityService.getByIdentityProviderId(authentication.getName());
    }

    public record TenantMembershipResponse(UUID tenantId, String tenantName, String tenantCode, String membershipStatus) {
        static TenantMembershipResponse from(UserTenantMembershipQueryService.UserTenantMembershipView view) {
            return new TenantMembershipResponse(
                    view.tenantId(), view.tenantName(), view.tenantCode(), view.membershipStatus());
        }
    }
}
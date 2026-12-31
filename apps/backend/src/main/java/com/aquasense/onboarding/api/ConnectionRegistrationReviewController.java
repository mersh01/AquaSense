package com.aquasense.onboarding.api;

import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.onboarding.application.ConnectionRegistrationReviewService;
import com.aquasense.shared.tenant.TenantContext;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/connection-registration-applications")
public class ConnectionRegistrationReviewController {

    private final ConnectionRegistrationReviewService reviews;
    private final UserIdentityApi userIdentity;

    public ConnectionRegistrationReviewController(
            ConnectionRegistrationReviewService reviews, UserIdentityApi userIdentity) {
        this.reviews = reviews;
        this.userIdentity = userIdentity;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.registration.review')")
    List<ConnectionRegistrationReviewService.ApplicationView> list(
            @RequestParam(required = false) String status) {
        return reviews.list(requireTenant(), status);
    }

    @PostMapping("/{applicationId}/approve")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.registration.review')")
    ConnectionRegistrationReviewService.ApplicationView approve(
            @PathVariable UUID applicationId, @RequestBody ApproveRequest body) {
        return reviews.approve(requireTenant(), requireUserId(), applicationId, body.customerId());
    }

    @PostMapping("/{applicationId}/reject")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('customer.registration.review')")
    ConnectionRegistrationReviewService.ApplicationView reject(@PathVariable UUID applicationId) {
        return reviews.reject(requireTenant(), requireUserId(), applicationId);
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

    public record ApproveRequest(@NotNull UUID customerId) {}
}

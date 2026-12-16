package com.aquasense.platform.api;

import com.aquasense.platform.application.PlatformTenantLifecycleService;
import com.aquasense.platform.infrastructure.PlatformTenantLifecycleRequestEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/platform/tenant-lifecycle-requests")
@PreAuthorize("hasRole('PLATFORM_OPERATOR')")
public class PlatformTenantLifecycleController {

    private final PlatformTenantLifecycleService lifecycleService;

    public PlatformTenantLifecycleController(PlatformTenantLifecycleService lifecycleService) {
        this.lifecycleService = lifecycleService;
    }

    @GetMapping
    List<LifecycleRequestResponse> listPending() {
        return lifecycleService.listPending().stream().map(LifecycleRequestResponse::from).toList();
    }

    @PostMapping("/{requestId}/approve")
    TenantLifecycleDecisionResponse approve(@PathVariable UUID requestId, Authentication authentication) {
        String principal = authentication != null ? authentication.getName() : "unknown";
        PlatformTenantLifecycleService.ApprovalResult result = lifecycleService.approve(requestId, principal);
        return new TenantLifecycleDecisionResponse(
                LifecycleRequestResponse.from(result.request()),
                PlatformTenantController.TenantResponse.from(result.tenant()));
    }

    @PostMapping("/{requestId}/reject")
    LifecycleRequestResponse reject(@PathVariable UUID requestId, Authentication authentication) {
        String principal = authentication != null ? authentication.getName() : "unknown";
        return LifecycleRequestResponse.from(lifecycleService.reject(requestId, principal));
    }

    public record LifecycleRequestResponse(
            UUID id,
            UUID tenantId,
            String action,
            String status,
            String requestedByPrincipal,
            String decidedByPrincipal,
            Instant createdAt,
            Instant decidedAt) {
        static LifecycleRequestResponse from(PlatformTenantLifecycleRequestEntity entity) {
            return new LifecycleRequestResponse(
                    entity.getId(),
                    entity.getTenantId(),
                    entity.getAction().name(),
                    entity.getStatus().name(),
                    entity.getRequestedByPrincipal(),
                    entity.getDecidedByPrincipal(),
                    entity.getCreatedAt(),
                    entity.getDecidedAt());
        }
    }

    public record TenantLifecycleDecisionResponse(
            LifecycleRequestResponse request, PlatformTenantController.TenantResponse tenant) {}
}
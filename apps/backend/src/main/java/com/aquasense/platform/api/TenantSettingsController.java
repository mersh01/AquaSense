package com.aquasense.platform.api;

import com.aquasense.platform.application.TenantSettingsService;
import com.aquasense.shared.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenant/settings")
public class TenantSettingsController {

    private final TenantSettingsService tenantSettingsService;

    public TenantSettingsController(TenantSettingsService tenantSettingsService) {
        this.tenantSettingsService = tenantSettingsService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('tenant.settings.read')")
    TenantSettingsResponse get() {
        UUID tenantId = TenantContext.requireTenantId();
        return new TenantSettingsResponse(tenantId, tenantSettingsService.getSettingsForCurrentTenant());
    }

    @PatchMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('tenant.settings.manage')")
    TenantSettingsResponse patch(@Valid @RequestBody PatchTenantSettingsRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        Map<String, Map<String, Object>> updated =
                tenantSettingsService.patchSettingsForCurrentTenant(request.settings());
        return new TenantSettingsResponse(tenantId, updated);
    }

    public record PatchTenantSettingsRequest(@NotNull Map<String, Map<String, Object>> settings) {
    }

    public record TenantSettingsResponse(UUID tenantId, Map<String, Map<String, Object>> settings) {
    }
}
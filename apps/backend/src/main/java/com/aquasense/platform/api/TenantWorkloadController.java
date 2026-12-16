package com.aquasense.platform.api;

import com.aquasense.shared.tenant.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenant/workload")
public class TenantWorkloadController {

    private final TenantWorkloadQuotaApi workloadQuotaApi;

    public TenantWorkloadController(TenantWorkloadQuotaApi workloadQuotaApi) {
        this.workloadQuotaApi = workloadQuotaApi;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('tenant.settings.read')")
    TenantWorkloadSnapshot usage() {
        return workloadQuotaApi.getSnapshot(TenantContext.requireTenantId());
    }
}
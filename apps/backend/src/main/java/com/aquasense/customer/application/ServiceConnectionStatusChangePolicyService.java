package com.aquasense.customer.application;

import com.aquasense.platform.api.TenantSettingsQueryApi;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class ServiceConnectionStatusChangePolicyService {

    private final TenantSettingsQueryApi tenantSettingsQueryApi;

    public ServiceConnectionStatusChangePolicyService(TenantSettingsQueryApi tenantSettingsQueryApi) {
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
    }

    public boolean requiresApproval(UUID tenantId) {
        return tenantSettingsQueryApi.resolveConnectionStatusChangesRequireApproval(tenantId);
    }
}
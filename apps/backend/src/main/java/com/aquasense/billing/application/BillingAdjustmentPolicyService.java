package com.aquasense.billing.application;

import com.aquasense.platform.api.TenantSettingsQueryApi;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class BillingAdjustmentPolicyService {

    private final TenantSettingsQueryApi tenantSettingsQueryApi;

    public BillingAdjustmentPolicyService(TenantSettingsQueryApi tenantSettingsQueryApi) {
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
    }

    public boolean requiresApproval(UUID tenantId) {
        return tenantSettingsQueryApi.resolveBillingAdjustmentsRequireApproval(tenantId);
    }
}
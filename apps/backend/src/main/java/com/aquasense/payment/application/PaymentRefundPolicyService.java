package com.aquasense.payment.application;

import com.aquasense.platform.api.TenantSettingsQueryApi;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class PaymentRefundPolicyService {

    private final TenantSettingsQueryApi tenantSettingsQueryApi;

    public PaymentRefundPolicyService(TenantSettingsQueryApi tenantSettingsQueryApi) {
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
    }

    public boolean requiresApproval(UUID tenantId) {
        return tenantSettingsQueryApi.resolvePaymentRefundsRequireApproval(tenantId);
    }
}
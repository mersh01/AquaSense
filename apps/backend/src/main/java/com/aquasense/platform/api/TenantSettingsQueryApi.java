package com.aquasense.platform.api;

import java.math.BigDecimal;
import java.util.UUID;

public interface TenantSettingsQueryApi {

    long DEFAULT_DEVICE_OFFLINE_THRESHOLD_HOURS = 72;
    long MIN_DEVICE_OFFLINE_THRESHOLD_HOURS = 1;
    long MAX_DEVICE_OFFLINE_THRESHOLD_HOURS = 720;

    BigDecimal DEFAULT_BILLING_VAT_RATE_PERCENT = BigDecimal.ZERO;
    BigDecimal MIN_BILLING_VAT_RATE_PERCENT = BigDecimal.ZERO;
    BigDecimal MAX_BILLING_VAT_RATE_PERCENT = new BigDecimal("100");

    long resolveDeviceOfflineThresholdHours(UUID tenantId);

    BigDecimal resolveBillingVatRatePercent(UUID tenantId);

    boolean resolveBillingAdjustmentsRequireApproval(UUID tenantId);

    boolean resolveConnectionStatusChangesRequireApproval(UUID tenantId);

    boolean resolvePaymentRefundsRequireApproval(UUID tenantId);

    int MIN_PAYMENT_SANDBOX_CALLBACK_SECRET_LENGTH = 16;

    /** Empty when sandbox callbacks are disabled for the tenant. */
    String resolvePaymentSandboxCallbackSecret(UUID tenantId);

    /**
     * Read-only callback secret lookup for unauthenticated payment webhooks.
     * Does not seed default tenant settings.
     */
    String findPaymentSandboxCallbackSecretConfigured(UUID tenantId);

    long DEFAULT_SUPPORT_RESPONSE_TARGET_HOURS = 24;
    long MIN_SUPPORT_RESPONSE_TARGET_HOURS = 1;
    long MAX_SUPPORT_RESPONSE_TARGET_HOURS = 720;

    long DEFAULT_SUPPORT_RESOLUTION_TARGET_HOURS = 72;
    long MIN_SUPPORT_RESOLUTION_TARGET_HOURS = 1;
    long MAX_SUPPORT_RESOLUTION_TARGET_HOURS = 2160;

    long resolveSupportResponseTargetHours(UUID tenantId);

    long resolveSupportResolutionTargetHours(UUID tenantId);

    BigDecimal DEFAULT_HIGH_CONSUMPTION_THRESHOLD_M3 = new BigDecimal("50.0");
    BigDecimal DEFAULT_LEAK_MIN_FLOW_M3_PER_HOUR = new BigDecimal("0.5");

    BigDecimal resolveHighConsumptionThresholdM3(UUID tenantId);

    BigDecimal resolveLeakMinFlowM3PerHour(UUID tenantId);

    boolean resolveManualReadingsRequireApproval(UUID tenantId);

    int DEFAULT_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT = 80;
    int MIN_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT = 50;
    int MAX_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT = 99;

    int resolveWorkloadQuotaNearLimitPercent(UUID tenantId);
}
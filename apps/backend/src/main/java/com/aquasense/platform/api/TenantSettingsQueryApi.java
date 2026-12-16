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

    boolean resolvePaymentRefundsRequireApproval(UUID tenantId);

    int MIN_PAYMENT_SANDBOX_CALLBACK_SECRET_LENGTH = 16;

    /** Empty when sandbox callbacks are disabled for the tenant. */
    String resolvePaymentSandboxCallbackSecret(UUID tenantId);
}
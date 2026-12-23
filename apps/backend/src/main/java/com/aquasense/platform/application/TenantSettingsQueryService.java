package com.aquasense.platform.application;

import com.aquasense.platform.api.TenantSettingsQueryApi;
import com.aquasense.platform.infrastructure.TenantSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantSettingsQueryService implements TenantSettingsQueryApi {


    private final TenantSettingsRepository tenantSettingsRepository;
    private final TenantSettingsInitializationService initializationService;

    public TenantSettingsQueryService(
            TenantSettingsRepository tenantSettingsRepository,
            TenantSettingsInitializationService initializationService) {
        this.tenantSettingsRepository = tenantSettingsRepository;
        this.initializationService = initializationService;
    }

    @Override
    @Transactional(readOnly = true)
    public long resolveDeviceOfflineThresholdHours(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parseThresholdHours(entity.getSettingValue()))
                .orElse(TenantSettingsQueryApi.DEFAULT_DEVICE_OFFLINE_THRESHOLD_HOURS);
    }

    static long parseThresholdHours(Map<String, Object> generalSettings) {
        if (generalSettings == null) {
            return TenantSettingsQueryApi.DEFAULT_DEVICE_OFFLINE_THRESHOLD_HOURS;
        }
        Object raw = generalSettings.get("deviceOfflineThresholdHours");
        if (raw == null) {
            return TenantSettingsQueryApi.DEFAULT_DEVICE_OFFLINE_THRESHOLD_HOURS;
        }
        long parsed =
                switch (raw) {
                    case Number number -> number.longValue();
                    case String text -> Long.parseLong(text.trim());
                    default -> TenantSettingsQueryApi.DEFAULT_DEVICE_OFFLINE_THRESHOLD_HOURS;
                };
        return Math.min(
                Math.max(parsed, TenantSettingsQueryApi.MIN_DEVICE_OFFLINE_THRESHOLD_HOURS),
                TenantSettingsQueryApi.MAX_DEVICE_OFFLINE_THRESHOLD_HOURS);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal resolveBillingVatRatePercent(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parseVatRatePercent(entity.getSettingValue()))
                .orElse(TenantSettingsQueryApi.DEFAULT_BILLING_VAT_RATE_PERCENT);
    }

    static BigDecimal parseVatRatePercent(Map<String, Object> generalSettings) {
        if (generalSettings == null) {
            return TenantSettingsQueryApi.DEFAULT_BILLING_VAT_RATE_PERCENT;
        }
        Object raw = generalSettings.get("billingVatRatePercent");
        if (raw == null) {
            return TenantSettingsQueryApi.DEFAULT_BILLING_VAT_RATE_PERCENT;
        }
        BigDecimal parsed =
                switch (raw) {
                    case BigDecimal decimal -> decimal;
                    case Number number -> BigDecimal.valueOf(number.doubleValue());
                    case String text -> new BigDecimal(text.trim());
                    default -> TenantSettingsQueryApi.DEFAULT_BILLING_VAT_RATE_PERCENT;
                };
        if (parsed.compareTo(TenantSettingsQueryApi.MIN_BILLING_VAT_RATE_PERCENT) < 0) {
            return TenantSettingsQueryApi.MIN_BILLING_VAT_RATE_PERCENT;
        }
        if (parsed.compareTo(TenantSettingsQueryApi.MAX_BILLING_VAT_RATE_PERCENT) > 0) {
            return TenantSettingsQueryApi.MAX_BILLING_VAT_RATE_PERCENT;
        }
        return parsed.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean resolveBillingAdjustmentsRequireApproval(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parseAdjustmentsRequireApproval(entity.getSettingValue()))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean resolveConnectionStatusChangesRequireApproval(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parseConnectionStatusChangesRequireApproval(entity.getSettingValue()))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean resolvePaymentRefundsRequireApproval(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parsePaymentRefundsRequireApproval(entity.getSettingValue()))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public long resolveSupportResponseTargetHours(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parseSupportResponseTargetHours(entity.getSettingValue()))
                .orElse(TenantSettingsQueryApi.DEFAULT_SUPPORT_RESPONSE_TARGET_HOURS);
    }

    @Override
    @Transactional(readOnly = true)
    public long resolveSupportResolutionTargetHours(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parseSupportResolutionTargetHours(entity.getSettingValue()))
                .orElse(TenantSettingsQueryApi.DEFAULT_SUPPORT_RESOLUTION_TARGET_HOURS);
    }

    @Override
    @Transactional(readOnly = true)
    public String resolvePaymentSandboxCallbackSecret(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return readPaymentSandboxCallbackSecret(tenantId);
    }

    @Override
    @Transactional(readOnly = true)
    public String findPaymentSandboxCallbackSecretConfigured(UUID tenantId) {
        return readPaymentSandboxCallbackSecret(tenantId);
    }

    private String readPaymentSandboxCallbackSecret(UUID tenantId) {
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parsePaymentSandboxCallbackSecret(entity.getSettingValue()))
                .orElse("");
    }

    static String parsePaymentSandboxCallbackSecret(Map<String, Object> generalSettings) {
        if (generalSettings == null) {
            return "";
        }
        Object raw = generalSettings.get("paymentSandboxCallbackSecret");
        if (raw == null) {
            return "";
        }
        String secret =
                switch (raw) {
                    case String text -> text.trim();
                    default -> "";
                };
        if (secret.length() < TenantSettingsQueryApi.MIN_PAYMENT_SANDBOX_CALLBACK_SECRET_LENGTH) {
            return "";
        }
        return secret;
    }

    static long parseSupportResponseTargetHours(Map<String, Object> generalSettings) {
        return parseBoundedLongSetting(
                generalSettings,
                "supportResponseTargetHours",
                TenantSettingsQueryApi.DEFAULT_SUPPORT_RESPONSE_TARGET_HOURS,
                TenantSettingsQueryApi.MIN_SUPPORT_RESPONSE_TARGET_HOURS,
                TenantSettingsQueryApi.MAX_SUPPORT_RESPONSE_TARGET_HOURS);
    }

    static long parseSupportResolutionTargetHours(Map<String, Object> generalSettings) {
        return parseBoundedLongSetting(
                generalSettings,
                "supportResolutionTargetHours",
                TenantSettingsQueryApi.DEFAULT_SUPPORT_RESOLUTION_TARGET_HOURS,
                TenantSettingsQueryApi.MIN_SUPPORT_RESOLUTION_TARGET_HOURS,
                TenantSettingsQueryApi.MAX_SUPPORT_RESOLUTION_TARGET_HOURS);
    }

    private static long parseBoundedLongSetting(
            Map<String, Object> generalSettings, String key, long defaultValue, long min, long max) {
        if (generalSettings == null) {
            return defaultValue;
        }
        Object raw = generalSettings.get(key);
        if (raw == null) {
            return defaultValue;
        }
        long parsed =
                switch (raw) {
                    case Number number -> number.longValue();
                    case String text -> {
                        try {
                            yield Long.parseLong(text.trim());
                        } catch (NumberFormatException ex) {
                            yield defaultValue;
                        }
                    }
                    default -> defaultValue;
                };
        return Math.min(Math.max(parsed, min), max);
    }

    static boolean parseAdjustmentsRequireApproval(Map<String, Object> generalSettings) {
        return parseBooleanSetting(generalSettings, "billingAdjustmentsRequireApproval");
    }

    static boolean parseConnectionStatusChangesRequireApproval(Map<String, Object> generalSettings) {
        return parseBooleanSetting(generalSettings, "connectionStatusChangesRequireApproval");
    }

    static boolean parsePaymentRefundsRequireApproval(Map<String, Object> generalSettings) {
        return parseBooleanSetting(generalSettings, "paymentRefundsRequireApproval");
    }

    private static boolean parseBooleanSetting(Map<String, Object> generalSettings, String key) {
        if (generalSettings == null) {
            return false;
        }
        Object raw = generalSettings.get(key);
        if (raw == null) {
            return false;
        }
        return switch (raw) {
            case Boolean value -> value;
            case String text -> Boolean.parseBoolean(text.trim());
            case Number number -> number.intValue() != 0;
            default -> false;
        };
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal resolveHighConsumptionThresholdM3(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parsePositiveDecimal(
                        entity.getSettingValue(),
                        "highConsumptionThresholdM3",
                        TenantSettingsQueryApi.DEFAULT_HIGH_CONSUMPTION_THRESHOLD_M3))
                .orElse(TenantSettingsQueryApi.DEFAULT_HIGH_CONSUMPTION_THRESHOLD_M3);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal resolveLeakMinFlowM3PerHour(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parsePositiveDecimal(
                        entity.getSettingValue(),
                        "leakMinFlowM3PerHour",
                        TenantSettingsQueryApi.DEFAULT_LEAK_MIN_FLOW_M3_PER_HOUR))
                .orElse(TenantSettingsQueryApi.DEFAULT_LEAK_MIN_FLOW_M3_PER_HOUR);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean resolveManualReadingsRequireApproval(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parseBooleanSetting(entity.getSettingValue(), "manualReadingsRequireApproval"))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public int resolveWorkloadQuotaNearLimitPercent(UUID tenantId) {
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository
                .findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL)
                .map(entity -> parseWorkloadQuotaNearLimitPercent(entity.getSettingValue()))
                .orElse(TenantSettingsQueryApi.DEFAULT_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT);
    }

    static int parseWorkloadQuotaNearLimitPercent(Map<String, Object> generalSettings) {
        if (generalSettings == null) {
            return TenantSettingsQueryApi.DEFAULT_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT;
        }
        Object raw = generalSettings.get("workloadQuotaNearLimitPercent");
        if (raw == null) {
            return TenantSettingsQueryApi.DEFAULT_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT;
        }
        int parsed = switch (raw) {
            case Number number -> number.intValue();
            case String text -> Integer.parseInt(text.trim());
            default -> TenantSettingsQueryApi.DEFAULT_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT;
        };
        return Math.min(
                Math.max(parsed, TenantSettingsQueryApi.MIN_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT),
                TenantSettingsQueryApi.MAX_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT);
    }

    private static BigDecimal parsePositiveDecimal(
            Map<String, Object> generalSettings, String key, BigDecimal defaultValue) {
        if (generalSettings == null) {
            return defaultValue;
        }
        Object raw = generalSettings.get(key);
        if (raw == null) {
            return defaultValue;
        }
        BigDecimal parsed = switch (raw) {
            case BigDecimal decimal -> decimal;
            case Number number -> BigDecimal.valueOf(number.doubleValue());
            case String text -> new BigDecimal(text.trim());
            default -> defaultValue;
        };
        return parsed.compareTo(BigDecimal.ZERO) > 0 ? parsed : defaultValue;
    }
}
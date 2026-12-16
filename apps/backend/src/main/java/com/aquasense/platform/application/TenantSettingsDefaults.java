package com.aquasense.platform.application;

import java.util.LinkedHashMap;
import java.util.Map;

public final class TenantSettingsDefaults {

    public static final String KEY_GENERAL = "general";
    public static final String KEY_ORGANIZATION = "organization";

    private TenantSettingsDefaults() {
    }

    public static Map<String, Map<String, Object>> approvedDefaults() {
        Map<String, Map<String, Object>> defaults = new LinkedHashMap<>();
        defaults.put(
                KEY_GENERAL,
                Map.of(
                        "billingNotificationsEnabled",
                        true,
                        "deviceOfflineThresholdHours",
                        72,
                        "billingVatRatePercent",
                        0,
                        "billingAdjustmentsRequireApproval",
                        false,
                        "paymentRefundsRequireApproval",
                        false,
                        "paymentSandboxCallbackSecret",
                        "",
                        "supportResponseTargetHours",
                        24,
                        "supportResolutionTargetHours",
                        72));
        defaults.put(KEY_ORGANIZATION, Map.of("maxHierarchyDepth", 10));
        return defaults;
    }
}
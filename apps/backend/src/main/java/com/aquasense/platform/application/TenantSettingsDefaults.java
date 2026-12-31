package com.aquasense.platform.application;

import java.util.LinkedHashMap;
import java.util.Map;

public final class TenantSettingsDefaults {

    public static final String KEY_GENERAL = "general";
    public static final String KEY_ORGANIZATION = "organization";
    public static final String KEY_QUOTAS = "quotas";

    private TenantSettingsDefaults() {
    }

    public static Map<String, Map<String, Object>> approvedDefaults() {
        Map<String, Map<String, Object>> defaults = new LinkedHashMap<>();
        defaults.put(
                KEY_GENERAL,
                Map.ofEntries(
                        Map.entry("billingNotificationsEnabled", true),
                        Map.entry("deviceOfflineThresholdHours", 72),
                        Map.entry("billingVatRatePercent", 0),
                        Map.entry("billingAdjustmentsRequireApproval", false),
                        Map.entry("connectionStatusChangesRequireApproval", false),
                        Map.entry("paymentRefundsRequireApproval", false),
                        Map.entry("paymentSandboxCallbackSecret", ""),
                        Map.entry("supportResponseTargetHours", 24),
                        Map.entry("supportResolutionTargetHours", 72),
                        Map.entry("highConsumptionThresholdM3", 50.0),
                        Map.entry("leakMinFlowM3PerHour", 0.5),
                        Map.entry("manualReadingsRequireApproval", false),
                        Map.entry("customerSelfRegistrationEnabled", false),
                        Map.entry("workloadQuotaNearLimitPercent", 80)));
        defaults.put(KEY_ORGANIZATION, Map.of("maxHierarchyDepth", 10));
        defaults.put(
                KEY_QUOTAS,
                Map.of(
                        "maxCustomers",
                        100_000,
                        "maxServiceConnections",
                        100_000,
                        "maxDevices",
                        50_000,
                        "maxTenantMemberships",
                        1_000));
        return defaults;
    }
}
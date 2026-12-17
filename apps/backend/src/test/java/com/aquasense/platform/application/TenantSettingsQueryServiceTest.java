package com.aquasense.platform.application;

import com.aquasense.platform.api.TenantSettingsQueryApi;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TenantSettingsQueryServiceTest {

    @Test
    void parsesAndClampsOfflineThreshold() {
        assertThat(TenantSettingsQueryService.parseThresholdHours(Map.of("deviceOfflineThresholdHours", 48)))
                .isEqualTo(48);
        assertThat(TenantSettingsQueryService.parseThresholdHours(Map.of("deviceOfflineThresholdHours", 0)))
                .isEqualTo(TenantSettingsQueryApi.MIN_DEVICE_OFFLINE_THRESHOLD_HOURS);
        assertThat(TenantSettingsQueryService.parseThresholdHours(Map.of("deviceOfflineThresholdHours", 9999)))
                .isEqualTo(TenantSettingsQueryApi.MAX_DEVICE_OFFLINE_THRESHOLD_HOURS);
    }

    @Test
    void parsesAndClampsBillingVatRatePercent() {
        assertThat(TenantSettingsQueryService.parseVatRatePercent(Map.of("billingVatRatePercent", 15)))
                .isEqualByComparingTo("15.00");
        assertThat(TenantSettingsQueryService.parseVatRatePercent(Map.of("billingVatRatePercent", -5)))
                .isEqualByComparingTo("0");
        assertThat(TenantSettingsQueryService.parseAdjustmentsRequireApproval(
                        Map.of("billingAdjustmentsRequireApproval", true)))
                .isTrue();
        assertThat(TenantSettingsQueryService.parseAdjustmentsRequireApproval(Map.of())).isFalse();
        assertThat(TenantSettingsQueryService.parsePaymentRefundsRequireApproval(
                        Map.of("paymentRefundsRequireApproval", true)))
                .isTrue();

        assertThat(TenantSettingsQueryService.parseVatRatePercent(Map.of("billingVatRatePercent", 150)))
                .isEqualByComparingTo("100");
    }

    @Test
    void parsesAndClampsWorkloadNearLimitPercent() {
        assertThat(TenantSettingsQueryService.parseWorkloadQuotaNearLimitPercent(
                        Map.of("workloadQuotaNearLimitPercent", 90)))
                .isEqualTo(90);
        assertThat(TenantSettingsQueryService.parseWorkloadQuotaNearLimitPercent(
                        Map.of("workloadQuotaNearLimitPercent", 40)))
                .isEqualTo(TenantSettingsQueryApi.MIN_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT);
        assertThat(TenantSettingsQueryService.parseWorkloadQuotaNearLimitPercent(
                        Map.of("workloadQuotaNearLimitPercent", 100)))
                .isEqualTo(TenantSettingsQueryApi.MAX_WORKLOAD_QUOTA_NEAR_LIMIT_PERCENT);
    }
}
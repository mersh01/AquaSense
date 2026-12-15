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
}
package com.aquasense.platform.application;

import com.aquasense.platform.api.TenantSettingsQueryApi;
import com.aquasense.platform.infrastructure.TenantSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
}
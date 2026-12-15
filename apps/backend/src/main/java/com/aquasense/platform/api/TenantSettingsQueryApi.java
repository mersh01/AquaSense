package com.aquasense.platform.api;

import java.util.UUID;

public interface TenantSettingsQueryApi {

    long DEFAULT_DEVICE_OFFLINE_THRESHOLD_HOURS = 72;
    long MIN_DEVICE_OFFLINE_THRESHOLD_HOURS = 1;
    long MAX_DEVICE_OFFLINE_THRESHOLD_HOURS = 720;

    long resolveDeviceOfflineThresholdHours(UUID tenantId);
}
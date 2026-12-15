package com.aquasense.billing.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class BillingDeviceScopeResolver {

    private final DeviceQueryApi deviceQueryApi;

    public BillingDeviceScopeResolver(DeviceQueryApi deviceQueryApi) {
        this.deviceQueryApi = deviceQueryApi;
    }

    public UUID resolveDeviceId(UUID deviceId, UUID serviceConnectionId) {
        if (deviceId != null && serviceConnectionId != null) {
            throw new IllegalArgumentException("Specify deviceId or serviceConnectionId, not both");
        }
        if (deviceId == null && serviceConnectionId == null) {
            throw new IllegalArgumentException("deviceId or serviceConnectionId is required");
        }
        UUID tenantId = TenantContext.requireTenantId();
        if (deviceId != null) {
            return deviceQueryApi
                    .findById(tenantId, deviceId)
                    .orElseThrow(() -> new UnknownBillingDeviceException(deviceId))
                    .id();
        }
        return deviceQueryApi
                .requireActiveDeviceForServiceConnection(tenantId, serviceConnectionId)
                .id();
    }
}
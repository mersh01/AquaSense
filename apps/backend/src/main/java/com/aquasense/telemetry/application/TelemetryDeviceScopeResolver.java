package com.aquasense.telemetry.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class TelemetryDeviceScopeResolver {

    private final DeviceQueryApi deviceQueryApi;

    public TelemetryDeviceScopeResolver(DeviceQueryApi deviceQueryApi) {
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
                    .orElseThrow(() -> new UnknownDeviceException(deviceId.toString()))
                    .id();
        }
        return deviceQueryApi
                .requireActiveDeviceForServiceConnection(tenantId, serviceConnectionId)
                .id();
    }
}
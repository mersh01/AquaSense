package com.aquasense.device.api;

import com.aquasense.device.application.DeviceInstallationManagementService;
import com.aquasense.device.infrastructure.DeviceInstallationEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/device-installations")
public class DeviceInstallationController {

    private final DeviceInstallationManagementService installationManagementService;

    public DeviceInstallationController(DeviceInstallationManagementService installationManagementService) {
        this.installationManagementService = installationManagementService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.read')")
    List<DeviceInstallationResponse> list(
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) UUID serviceConnectionId) {
        if (deviceId != null && serviceConnectionId != null) {
            throw new IllegalArgumentException("Specify deviceId or serviceConnectionId, not both");
        }
        if (deviceId == null && serviceConnectionId == null) {
            throw new IllegalArgumentException("deviceId or serviceConnectionId is required");
        }
        var installations = deviceId != null
                ? installationManagementService.listForDevice(deviceId)
                : installationManagementService.listForServiceConnection(serviceConnectionId);
        return installations.stream().map(DeviceInstallationResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.install')")
    DeviceInstallationResponse install(@Valid @RequestBody InstallDeviceRequest request) {
        return DeviceInstallationResponse.from(installationManagementService.install(
                request.deviceId(), request.serviceConnectionId(), request.notes()));
    }

    @PostMapping("/{installationId}/removal")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.install')")
    DeviceInstallationResponse remove(
            @PathVariable UUID installationId, @Valid @RequestBody RemoveInstallationRequest request) {
        return DeviceInstallationResponse.from(
                installationManagementService.remove(installationId, request.notes()));
    }

    public record InstallDeviceRequest(
            @NotNull UUID deviceId,
            @NotNull UUID serviceConnectionId,
            @Size(max = 2000) String notes) {
    }

    public record RemoveInstallationRequest(@Size(max = 2000) String notes) {
    }

    public record DeviceInstallationResponse(
            UUID id,
            UUID deviceId,
            UUID serviceConnectionId,
            String installationStatus,
            java.time.Instant installedAt,
            String notes) {
        static DeviceInstallationResponse from(DeviceInstallationEntity entity) {
            return new DeviceInstallationResponse(
                    entity.getId(),
                    entity.getDeviceId(),
                    entity.getServiceConnectionId(),
                    entity.getInstallationStatus(),
                    entity.getInstalledAt(),
                    entity.getNotes());
        }
    }
}
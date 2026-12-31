package com.aquasense.device.api;

import com.aquasense.device.application.DeviceCredentialProvisioningService;
import com.aquasense.device.application.DeviceInstallLocationService;
import com.aquasense.device.application.DeviceRegistryService;
import com.aquasense.device.infrastructure.DeviceCredentialEntity;
import com.aquasense.device.infrastructure.DeviceEntity;
import com.aquasense.device.infrastructure.DeviceModelEntity;
import com.aquasense.device.infrastructure.DeviceModelRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class DeviceController {

    private static final int MAX_PAGE_SIZE = 100;

    private final DeviceRegistryService deviceRegistryService;
    private final DeviceInstallLocationService deviceInstallLocationService;
    private final DeviceCredentialProvisioningService credentialProvisioningService;
    private final DeviceModelRepository deviceModelRepository;

    public DeviceController(
            DeviceRegistryService deviceRegistryService,
            DeviceInstallLocationService deviceInstallLocationService,
            DeviceCredentialProvisioningService credentialProvisioningService,
            DeviceModelRepository deviceModelRepository) {
        this.deviceRegistryService = deviceRegistryService;
        this.deviceInstallLocationService = deviceInstallLocationService;
        this.credentialProvisioningService = credentialProvisioningService;
        this.deviceModelRepository = deviceModelRepository;
    }

    @GetMapping("/device-models")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.read')")
    List<DeviceModelResponse> listModels() {
        return deviceModelRepository.findAll(Sort.by("manufacturer").ascending()).stream()
                .map(DeviceModelResponse::from)
                .toList();
    }

    @GetMapping("/devices")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.read')")
    PagedDeviceResponse listDevices(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<DeviceEntity> result = deviceRegistryService.listDevices(
                q, PageRequest.of(page, safeSize, Sort.by("serialNumber").ascending()));
        return PagedDeviceResponse.from(result);
    }

    @GetMapping("/devices/{deviceId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.read')")
    DeviceResponse getDevice(@PathVariable UUID deviceId) {
        return DeviceResponse.from(deviceRegistryService.getDevice(deviceId));
    }

    @PostMapping("/devices")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.create')")
    DeviceResponse register(@Valid @RequestBody RegisterDeviceRequest request) {
        DeviceEntity created = deviceRegistryService.registerDevice(
                request.deviceModelId(),
                request.serialNumber(),
                request.externalDeviceId(),
                request.firmwareVersion());
        return DeviceResponse.from(created);
    }

    @PostMapping("/devices/{deviceId}/credentials")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.credential.provision')")
    DeviceCredentialResponse provisionCredential(@PathVariable UUID deviceId) {
        DeviceCredentialEntity credential = credentialProvisioningService.provisionMqttCredential(deviceId);
        return DeviceCredentialResponse.from(credential);
    }

    @PatchMapping("/devices/{deviceId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.update')")
    DeviceResponse update(@PathVariable UUID deviceId, @Valid @RequestBody UpdateDeviceRequest request) {
        DeviceEntity updated =
                deviceRegistryService.updateDevice(deviceId, request.status(), request.firmwareVersion());
        return DeviceResponse.from(updated);
    }

    @PatchMapping("/devices/{deviceId}/install-location")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.update')")
    DeviceResponse updateInstallLocation(
            @PathVariable UUID deviceId, @Valid @RequestBody UpdateInstallLocationRequest request) {
        deviceInstallLocationService.updateInstallLocation(
                deviceId,
                request.latitude(),
                request.longitude(),
                request.locationSource(),
                request.accuracyMeters());
        return DeviceResponse.from(deviceRegistryService.getDevice(deviceId));
    }

    public record UpdateInstallLocationRequest(
            @NotNull BigDecimal latitude,
            @NotNull BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {}

    public record RegisterDeviceRequest(
            @NotNull UUID deviceModelId,
            @NotBlank @Size(max = 150) String serialNumber,
            @NotBlank @Size(max = 150) String externalDeviceId,
            @Size(max = 100) String firmwareVersion) {
    }

    public record UpdateDeviceRequest(
            @Pattern(regexp = "REGISTERED|PROVISIONED|ACTIVE|INACTIVE|DECOMMISSIONED") String status,
            @Size(max = 100) String firmwareVersion) {
    }

    public record DeviceModelResponse(
            UUID id,
            String manufacturer,
            String modelName,
            String hardwareVersion,
            String protocol) {
        static DeviceModelResponse from(DeviceModelEntity entity) {
            return new DeviceModelResponse(
                    entity.getId(),
                    entity.getManufacturer(),
                    entity.getModelName(),
                    entity.getHardwareVersion(),
                    entity.getProtocol());
        }
    }

    @GetMapping("/devices/{deviceId}/credentials")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.read')")
    java.util.List<DeviceCredentialResponse> listCredentials(@PathVariable UUID deviceId) {
        return credentialProvisioningService.listCredentials(deviceId).stream()
                .map(DeviceCredentialResponse::from)
                .toList();
    }

    @PostMapping("/devices/{deviceId}/credentials/{credentialId}/revocation")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('device.credential.revoke')")
    DeviceCredentialResponse revokeCredential(@PathVariable UUID deviceId, @PathVariable UUID credentialId) {
        return DeviceCredentialResponse.from(
                credentialProvisioningService.revokeCredential(deviceId, credentialId));
    }

    public record DeviceCredentialResponse(
            UUID id, String credentialType, java.time.Instant createdAt, java.time.Instant revokedAt) {
        static DeviceCredentialResponse from(DeviceCredentialEntity entity) {
            return new DeviceCredentialResponse(
                    entity.getId(),
                    entity.getCredentialType(),
                    entity.getCreatedAt(),
                    entity.getRevokedAt());
        }
    }

    public record DeviceResponse(
            UUID id,
            UUID deviceModelId,
            String serialNumber,
            String externalDeviceId,
            String status,
            String firmwareVersion,
            java.time.Instant lastSeenAt,
            BigDecimal installLatitude,
            BigDecimal installLongitude,
            String installLocationSource,
            BigDecimal installLocationAccuracyMeters) {
        static DeviceResponse from(DeviceEntity entity) {
            return new DeviceResponse(
                    entity.getId(),
                    entity.getDeviceModelId(),
                    entity.getSerialNumber(),
                    entity.getExternalDeviceId(),
                    entity.getStatus(),
                    entity.getFirmwareVersion(),
                    entity.getLastSeenAt(),
                    entity.getInstallLatitude(),
                    entity.getInstallLongitude(),
                    entity.getInstallLocationSource(),
                    entity.getInstallLocationAccuracyMeters());
        }
    }

    public record PagedDeviceResponse(
            List<DeviceResponse> content, int page, int size, long totalElements, int totalPages) {
        static PagedDeviceResponse from(Page<DeviceEntity> page) {
            return new PagedDeviceResponse(
                    page.getContent().stream().map(DeviceResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}
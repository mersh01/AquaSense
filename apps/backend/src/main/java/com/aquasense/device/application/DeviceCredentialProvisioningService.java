package com.aquasense.device.application;

import com.aquasense.device.infrastructure.DeviceCredentialEntity;
import com.aquasense.device.infrastructure.DeviceCredentialRepository;
import com.aquasense.device.infrastructure.DeviceEntity;
import com.aquasense.shared.secrets.DeviceSecretStore;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DeviceCredentialProvisioningService {

    public static final String TYPE_MQTT_PASSWORD = "MQTT_PASSWORD";

    private final DeviceCredentialRepository credentialRepository;
    private final DeviceRegistryService deviceRegistryService;
    private final DeviceSecretStore deviceSecretStore;

    public DeviceCredentialProvisioningService(
            DeviceCredentialRepository credentialRepository,
            DeviceRegistryService deviceRegistryService,
            DeviceSecretStore deviceSecretStore) {
        this.credentialRepository = credentialRepository;
        this.deviceRegistryService = deviceRegistryService;
        this.deviceSecretStore = deviceSecretStore;
    }

    @Transactional(readOnly = true)
    public List<DeviceCredentialEntity> listCredentials(UUID deviceId) {
        UUID tenantId = TenantContext.requireTenantId();
        deviceRegistryService.getDevice(deviceId);
        return credentialRepository.findByTenantIdAndDeviceIdOrderByCreatedAtDesc(tenantId, deviceId);
    }

    @Transactional
    public DeviceCredentialEntity provisionMqttCredential(UUID deviceId) {
        UUID tenantId = TenantContext.requireTenantId();
        DeviceEntity device = deviceRegistryService.getDevice(deviceId);

        UUID credentialId = UUID.randomUUID();
        String secretReference =
                "aquasense://tenants/" + tenantId + "/devices/" + device.getId() + "/credentials/" + credentialId;

        DeviceCredentialEntity credential = new DeviceCredentialEntity();
        credential.setId(credentialId);
        credential.setTenantId(tenantId);
        credential.setDeviceId(device.getId());
        credential.setCredentialType(TYPE_MQTT_PASSWORD);
        credential.setSecretReference(secretReference);
        DeviceCredentialEntity saved = credentialRepository.save(credential);

        device.setStatus("PROVISIONED");
        return saved;
    }

    @Transactional
    public DeviceCredentialEntity revokeCredential(UUID deviceId, UUID credentialId) {
        UUID tenantId = TenantContext.requireTenantId();
        deviceRegistryService.getDevice(deviceId);

        DeviceCredentialEntity credential = credentialRepository
                .findByTenantIdAndIdAndDeviceId(tenantId, credentialId, deviceId)
                .orElseThrow(() -> new DeviceCredentialNotFoundException(credentialId));
        if (credential.getRevokedAt() != null) {
            throw new DeviceCredentialAlreadyRevokedException(credentialId);
        }

        deviceSecretStore.revokeSecret(credential.getSecretReference());
        credential.setRevokedAt(Instant.now());
        return credential;
    }
}
package com.aquasense.device.application;

import com.aquasense.device.infrastructure.DeviceCredentialEntity;
import com.aquasense.device.infrastructure.DeviceCredentialRepository;
import com.aquasense.device.infrastructure.DeviceEntity;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class DeviceCredentialProvisioningService {

    public static final String TYPE_MQTT_PASSWORD = "MQTT_PASSWORD";

    private final DeviceCredentialRepository credentialRepository;
    private final DeviceRegistryService deviceRegistryService;

    public DeviceCredentialProvisioningService(
            DeviceCredentialRepository credentialRepository, DeviceRegistryService deviceRegistryService) {
        this.credentialRepository = credentialRepository;
        this.deviceRegistryService = deviceRegistryService;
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
}
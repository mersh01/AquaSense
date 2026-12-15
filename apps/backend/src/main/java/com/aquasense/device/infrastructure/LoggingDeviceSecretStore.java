package com.aquasense.device.infrastructure;

import com.aquasense.shared.secrets.DeviceSecretStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingDeviceSecretStore implements DeviceSecretStore {

    private static final Logger log = LoggerFactory.getLogger(LoggingDeviceSecretStore.class);

    @Override
    public void revokeSecret(String secretReference) {
        log.info("Device secret revoke requested for reference={}", secretReference);
    }
}
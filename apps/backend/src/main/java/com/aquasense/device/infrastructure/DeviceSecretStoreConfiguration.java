package com.aquasense.device.infrastructure;

import com.aquasense.shared.secrets.DeviceSecretStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class DeviceSecretStoreConfiguration {

    @Bean
    @Profile("!prod")
    DeviceSecretStore loggingDeviceSecretStore() {
        return new LoggingDeviceSecretStore();
    }

    @Bean
    @Profile("prod")
    DeviceSecretStore productionDeviceSecretStore() {
        return new ProductionDeviceSecretStore();
    }
}
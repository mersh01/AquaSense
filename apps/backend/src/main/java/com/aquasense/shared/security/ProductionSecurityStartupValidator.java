package com.aquasense.shared.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

@Component
public class ProductionSecurityStartupValidator {

    private final Environment environment;
    private final boolean devUsersEnabled;

    public ProductionSecurityStartupValidator(
            Environment environment,
            @Value("${aquasense.security.dev-users.enabled:false}") boolean devUsersEnabled) {
        this.environment = environment;
        this.devUsersEnabled = devUsersEnabled;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void validateProductionSecurity() {
        if (!isProductionProfile()) {
            return;
        }
        if (devUsersEnabled) {
            throw new IllegalStateException(
                    "aquasense.security.dev-users.enabled must be false when the prod profile is active");
        }
        if (!Arrays.asList(environment.getActiveProfiles()).contains("oidc")) {
            throw new IllegalStateException("Production deployments must activate the oidc Spring profile");
        }
    }

    private boolean isProductionProfile() {
        return Arrays.asList(environment.getActiveProfiles()).contains("prod");
    }
}
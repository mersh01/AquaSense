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
    private final String datasourceUsername;
    private final String flywayUsername;

    public ProductionSecurityStartupValidator(
            Environment environment,
            @Value("${aquasense.security.dev-users.enabled:false}") boolean devUsersEnabled,
            @Value("${spring.datasource.username}") String datasourceUsername,
            @Value("${spring.flyway.user:}") String flywayUsername) {
        this.environment = environment;
        this.devUsersEnabled = devUsersEnabled;
        this.datasourceUsername = datasourceUsername;
        this.flywayUsername = flywayUsername;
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
        if (flywayUsername == null
                || flywayUsername.isBlank()
                || flywayUsername.equals(datasourceUsername)) {
            throw new IllegalStateException(
                    "Production requires a dedicated Flyway migration user distinct from the runtime datasource user"
                            + " (set AQUASENSE_FLYWAY_USER)");
        }
    }

    private boolean isProductionProfile() {
        return Arrays.asList(environment.getActiveProfiles()).contains("prod");
    }
}
package com.aquasense.onboarding.application;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
public class OnboardingProductionGuard {

    private final Environment environment;

    public OnboardingProductionGuard(Environment environment) {
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    void validateOnboardingProductionConfig() {
        String provider = environment.getProperty("aquasense.onboarding.sms.provider", "fake");
        if (provider == null || provider.isBlank() || "fake".equalsIgnoreCase(provider)) {
            throw new IllegalStateException(
                    "Production refuses to start without a real SMS provider"
                            + " (set AQUASENSE_ONBOARDING_SMS_PROVIDER; fake is not allowed)");
        }
        boolean adminEnabled = environment.getProperty(
                "aquasense.onboarding.keycloak.admin.enabled", Boolean.class, false);
        if (!adminEnabled) {
            throw new IllegalStateException(
                    "Production requires aquasense.onboarding.keycloak.admin.enabled=true");
        }
        String secret = environment.getProperty("aquasense.onboarding.keycloak.admin.client-secret", "");
        if (secret == null || secret.isBlank() || "change-me-provisioning-client-secret".equals(secret)) {
            throw new IllegalStateException(
                    "Production requires a non-default AQUASENSE_KEYCLOAK_PROVISIONING_SECRET");
        }
    }
}

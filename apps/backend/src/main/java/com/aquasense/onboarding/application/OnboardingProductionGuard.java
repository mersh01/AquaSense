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
    void rejectFakeSmsInProduction() {
        String provider = environment.getProperty("aquasense.onboarding.sms.provider", "fake");
        if ("fake".equalsIgnoreCase(provider)) {
            throw new IllegalStateException(
                    "Production refuses to start with aquasense.onboarding.sms.provider=fake; configure a real SMS provider");
        }
    }
}
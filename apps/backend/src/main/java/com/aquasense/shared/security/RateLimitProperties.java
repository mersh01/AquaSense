package com.aquasense.shared.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aquasense.security.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        int paymentCallbackMaxPerMinute,
        int telemetryIngestMaxPerMinute) {

    public RateLimitProperties() {
        this(true, 120, 600);
    }
}
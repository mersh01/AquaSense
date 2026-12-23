package com.aquasense.shared.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "aquasense.security.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        int paymentCallbackMaxPerMinute,
        int telemetryIngestMaxPerMinute,
        boolean trustForwardedHeaders,
        List<String> trustedProxyAddresses,
        int maxCounterEntries) {

    public RateLimitProperties() {
        this(true, 120, 600, false, List.of(), 5_000);
    }
}
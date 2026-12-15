package com.aquasense.shared.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.UUID;

@ConfigurationProperties(prefix = "aquasense.security.dev-users")
public record DevSecurityUsersProperties(
        boolean enabled,
        List<DevUser> users
) {
    public record DevUser(
            String username,
            String password,
            List<String> roles,
            List<UUID> tenantIds
    ) {
    }
}
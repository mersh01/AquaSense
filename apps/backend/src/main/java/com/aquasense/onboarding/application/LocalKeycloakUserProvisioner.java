package com.aquasense.onboarding.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory provisioner for local runs that have not enabled the Keycloak Admin API.
 */
@Component
@Profile("!test & !prod")
@ConditionalOnProperty(
        name = "aquasense.onboarding.keycloak.admin.enabled",
        havingValue = "false",
        matchIfMissing = true)
public class LocalKeycloakUserProvisioner implements KeycloakUserProvisioner {

    private final Map<String, String> usernameToId = new ConcurrentHashMap<>();

    @Override
    public ProvisionResult ensureUser(String phoneUsername, String email, String fullName, char[] password) {
        Arrays.fill(password, '\0');
        return findUserIdByUsername(phoneUsername)
                .map(id -> new ProvisionResult(id, false))
                .orElseGet(() -> {
                    String id = UUID.randomUUID().toString();
                    usernameToId.put(phoneUsername, id);
                    return new ProvisionResult(id, true);
                });
    }

    @Override
    public void setPassword(String keycloakUserId, char[] password) {
        Arrays.fill(password, '\0');
    }

    @Override
    public void logoutAllSessions(String keycloakUserId) {}

    @Override
    public Optional<String> findUserIdByUsername(String phoneUsername) {
        return Optional.ofNullable(usernameToId.get(phoneUsername));
    }

    @Override
    public void assignRealmRole(String keycloakUserId, String roleName) {}
}

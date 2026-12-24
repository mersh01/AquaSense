package com.aquasense.onboarding.application;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Profile({"test", "dev"})
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "aquasense.onboarding.keycloak.admin.enabled",
        havingValue = "false",
        matchIfMissing = true)
public class TestKeycloakUserProvisioner implements KeycloakUserProvisioner {

    private final Map<String, String> usernameToId = new ConcurrentHashMap<>();

    @Override
    public ProvisionResult ensureUser(String phoneUsername, String email, String fullName, char[] password) {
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
}
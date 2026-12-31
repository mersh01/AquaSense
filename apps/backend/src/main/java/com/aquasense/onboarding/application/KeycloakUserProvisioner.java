package com.aquasense.onboarding.application;

import java.util.Optional;

public interface KeycloakUserProvisioner {

    ProvisionResult ensureUser(String phoneUsername, String email, String fullName, char[] password);

    void setPassword(String keycloakUserId, char[] password);

    void logoutAllSessions(String keycloakUserId);

    Optional<String> findUserIdByUsername(String phoneUsername);

    void assignRealmRole(String keycloakUserId, String roleName);

    record ProvisionResult(String keycloakUserId, boolean created) {}
}
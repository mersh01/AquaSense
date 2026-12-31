package com.aquasense.identity.api;

import java.util.Optional;
import java.util.UUID;

public interface OnboardingIdentityApi {

    Optional<UUID> findUserIdByPhoneE164(String phoneE164);

    Optional<UUID> findUserIdByEmail(String email);

    boolean isPhoneTaken(String phoneE164);

    boolean isEmailTaken(String email);

    UserProvisionResult provisionPhoneUser(
            String keycloakSubject, String phoneE164, String email, String fullName, boolean phoneVerified);

    void markPhoneVerified(UUID userId, String phoneE164);

    void setPhoneVerificationRequired(UUID userId, boolean required);

    record UserProvisionResult(UUID userId, boolean created) {}
}
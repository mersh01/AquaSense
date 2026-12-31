package com.aquasense.onboarding.application;

import com.aquasense.identity.api.DuplicateEmailException;
import com.aquasense.identity.api.OnboardingIdentityApi;
import com.aquasense.identity.api.TenantMembershipCommandApi;
import com.aquasense.onboarding.domain.OnboardingRejectedException;
import com.aquasense.shared.phone.PhoneE164;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.UUID;

@Service
public class PlatformPersonProvisioningService {

    static final String PLATFORM_OPERATOR_ROLE = "PLATFORM_OPERATOR";

    private final KeycloakUserProvisioner keycloak;
    private final OnboardingIdentityApi identity;
    private final TenantMembershipCommandApi memberships;

    public PlatformPersonProvisioningService(
            KeycloakUserProvisioner keycloak,
            OnboardingIdentityApi identity,
            TenantMembershipCommandApi memberships) {
        this.keycloak = keycloak;
        this.identity = identity;
        this.memberships = memberships;
    }

    @Transactional
    public ProvisionedPerson createPlatformOperator(String phone, String email, String fullName, String password) {
        String normalized = requirePerson(phone, email, fullName, password);
        String normalizedEmail = email.trim();
        if (identity.isEmailTaken(normalizedEmail)) {
            throw new DuplicateEmailException();
        }
        char[] secret = password.toCharArray();
        try {
            KeycloakUserProvisioner.ProvisionResult provisioned =
                    keycloak.ensureUser(normalized, normalizedEmail, fullName.trim(), secret);
            OnboardingIdentityApi.UserProvisionResult user = identity.provisionPhoneUser(
                    provisioned.keycloakUserId(), normalized, normalizedEmail, fullName.trim(), true);
            keycloak.assignRealmRole(provisioned.keycloakUserId(), PLATFORM_OPERATOR_ROLE);
            return new ProvisionedPerson(user.userId(), normalized, user.created());
        } finally {
            Arrays.fill(secret, '\0');
        }
    }

    @Transactional
    public ProvisionedPerson createTenantAdministrator(
            UUID tenantId, String phone, String email, String fullName, String password, String initialRoleCode) {
        String normalized = requirePerson(phone, email, fullName, password);
        String role = initialRoleCode == null || initialRoleCode.isBlank() ? "TENANT_ADMIN" : initialRoleCode.trim();
        UUID existing = identity.findUserIdByPhoneE164(normalized).orElse(null);
        if (existing != null) {
            memberships.grantWithInitialRole(tenantId, existing, role);
            return new ProvisionedPerson(existing, normalized, false);
        }
        String normalizedEmail = email.trim();
        if (identity.isEmailTaken(normalizedEmail)) {
            throw new DuplicateEmailException();
        }
        char[] secret = password.toCharArray();
        try {
            KeycloakUserProvisioner.ProvisionResult provisioned =
                    keycloak.ensureUser(normalized, normalizedEmail, fullName.trim(), secret);
            OnboardingIdentityApi.UserProvisionResult user = identity.provisionPhoneUser(
                    provisioned.keycloakUserId(), normalized, normalizedEmail, fullName.trim(), true);
            memberships.grantWithInitialRole(tenantId, user.userId(), role);
            return new ProvisionedPerson(user.userId(), normalized, user.created());
        } finally {
            Arrays.fill(secret, '\0');
        }
    }

    private static String requirePerson(String phone, String email, String fullName, String password) {
        if (email == null || email.isBlank() || fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Name and email are required");
        }
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters");
        }
        try {
            return PhoneE164.normalize(phone);
        } catch (RuntimeException ex) {
            throw new OnboardingRejectedException();
        }
    }

    public record ProvisionedPerson(UUID userId, String phoneE164, boolean created) {}
}

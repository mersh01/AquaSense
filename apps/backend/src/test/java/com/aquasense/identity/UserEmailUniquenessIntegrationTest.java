package com.aquasense.identity;

import com.aquasense.identity.api.DuplicateEmailException;
import com.aquasense.identity.api.OnboardingIdentityApi;
import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.identity.infrastructure.UserRepository;
import com.aquasense.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class UserEmailUniquenessIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private UserIdentityService users;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OnboardingIdentityApi onboardingIdentity;

    @Test
    void rejectsSecondAccountWithTheSameEmailIgnoringCase() {
        String email = "unique-" + UUID.randomUUID() + "@example.com";
        users.findOrCreate("email-owner-" + UUID.randomUUID(), email, "Owner");

        assertThatThrownBy(() -> users.findOrCreate(
                        "email-other-" + UUID.randomUUID(), email.toUpperCase(), "Other"))
                .isInstanceOf(DuplicateEmailException.class);
        assertThat(userRepository.findByEmailIgnoreCase(email)).isPresent();
    }

    @Test
    void rejectsPhoneProvisioningWhenEmailBelongsToAnotherUser() {
        String email = "phone-" + UUID.randomUUID() + "@example.com";
        users.findOrCreate("email-owner-" + UUID.randomUUID(), email, "Owner");

        assertThatThrownBy(() -> onboardingIdentity.provisionPhoneUser(
                        "kc-" + UUID.randomUUID(),
                        "+25191100" + String.format("%04d", Math.abs(UUID.randomUUID().hashCode() % 10000)),
                        email,
                        "Invitee",
                        true))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void relinksKeycloakSubjectWhenEmailAlreadyRegistered() {
        String email = "jwt-link-" + UUID.randomUUID() + "@example.com";
        String legacySubject = "email-owner-" + UUID.randomUUID();
        users.findOrCreate(legacySubject, email, "Owner");

        String keycloakSubject = "kc-" + UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("fixture")
                .header("alg", "RS256")
                .subject(keycloakSubject)
                .claim("email", email)
                .claim("name", "Owner")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        var synced = users.syncFromJwt(jwt);
        assertThat(synced.getIdentityProviderId()).isEqualTo(keycloakSubject);
        assertThat(userRepository.findByEmailIgnoreCase(email)).map(u -> u.getIdentityProviderId()).contains(keycloakSubject);
    }
}

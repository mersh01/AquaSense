package com.aquasense.onboarding;

import com.aquasense.onboarding.application.RestKeycloakUserProvisioner;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class RestKeycloakUserProvisionerTest {

    @Test
    void splitsFullNameIntoKeycloakFirstAndLastName() {
        assertThat(RestKeycloakUserProvisioner.splitFullName("Live Register Check"))
                .containsExactly("Live Register", "Check");
        assertThat(RestKeycloakUserProvisioner.splitFullName("Selam"))
                .containsExactly("Selam", "Selam");
        assertThat(RestKeycloakUserProvisioner.splitFullName(" "))
                .containsExactly("Customer", "User");
    }

    @Test
    void readsCreatedUserIdFromKeycloakLocationHeader() {
        assertThat(RestKeycloakUserProvisioner.userIdFromLocation(
                        URI.create("http://localhost:8180/admin/realms/aquasense/users/abc-123")))
                .contains("abc-123");
    }
}

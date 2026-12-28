package com.aquasense.shared.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductionSecurityStartupValidatorTest {

    @Test
    void rejectsDevUsersWhenProdProfileIsActive() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod", "oidc");
        ProductionSecurityStartupValidator validator =
                new ProductionSecurityStartupValidator(environment, true, "aquasense_app", "aquasense_flyway", false);

        assertThatThrownBy(validator::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dev-users.enabled must be false");
    }

    @Test
    void rejectsProdWithoutOidcProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        ProductionSecurityStartupValidator validator =
                new ProductionSecurityStartupValidator(environment, false, "aquasense_app", "aquasense_flyway", false);

        assertThatThrownBy(validator::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("oidc");
    }

    @Test
    void rejectsProdWhenFlywaySharesRuntimeDatabaseUser() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod", "oidc");
        ProductionSecurityStartupValidator validator =
                new ProductionSecurityStartupValidator(environment, false, "aquasense_app", "aquasense_app", false);

        assertThatThrownBy(validator::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Flyway migration user");
    }

    @Test
    void rejectsProdWhenSandboxPaymentCallbacksRemainEnabled() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod", "oidc");
        ProductionSecurityStartupValidator validator =
                new ProductionSecurityStartupValidator(environment, false, "aquasense_app", "aquasense_flyway", true);

        assertThatThrownBy(validator::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sandbox-callbacks.enabled=false");
    }
}
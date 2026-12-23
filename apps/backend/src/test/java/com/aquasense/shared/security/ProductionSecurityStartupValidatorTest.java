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
                new ProductionSecurityStartupValidator(environment, true);

        assertThatThrownBy(validator::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dev-users.enabled must be false");
    }

    @Test
    void rejectsProdWithoutOidcProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        ProductionSecurityStartupValidator validator =
                new ProductionSecurityStartupValidator(environment, false);

        assertThatThrownBy(validator::validateProductionSecurity)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("oidc");
    }
}
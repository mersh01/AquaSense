package com.aquasense.identity;

import com.aquasense.identity.infrastructure.UserRepository;
import com.aquasense.support.PostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "oidc"})
class OidcUserProvisioningIntegrationTest extends PostgresIntegrationTest {

    private static final String SUBJECT = "kc-subject-provision-3001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @TestConfiguration
    static class OidcJwtDecoderTestConfig {

        @Bean
        @Primary
        JwtDecoder jwtDecoder() {
            return token -> Jwt.withTokenValue(token)
                    .header("alg", "RS256")
                    .subject(SUBJECT)
                    .claim("email", "provision@example.com")
                    .claim("name", "Provisioned User")
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .build();
        }
    }

    @Test
    void bearerJwtAuthenticatesAndPersistsUserProfile() throws Exception {
        assertThat(userRepository.findByIdentityProviderId(SUBJECT)).isEmpty();

        mockMvc.perform(get("/api/v1/permissions").header("Authorization", "Bearer integration-token"))
                .andExpect(status().isOk());

        assertThat(userRepository.findByIdentityProviderId(SUBJECT)).isPresent();
    }
}
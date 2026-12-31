package com.aquasense.onboarding;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "oidc"})
class OidcPublicOnboardingAccessIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @TestConfiguration
    static class OidcJwtDecoderTestConfig {
        @Bean
        @Primary
        JwtDecoder jwtDecoder() {
            return token -> Jwt.withTokenValue(token)
                    .header("alg", "RS256")
                    .subject("kc-public-onboarding")
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .build();
        }
    }

    @Test
    void publicUtilitiesDoNotRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/public/onboarding/utilities")).andExpect(status().isOk());
    }

    @Test
    void staffReviewRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/connection-registration-applications")
                        .header("X-Tenant-ID", "98a19e1d-0922-4965-aff6-fc2a41ff457f"))
                .andExpect(status().isForbidden());
    }
}

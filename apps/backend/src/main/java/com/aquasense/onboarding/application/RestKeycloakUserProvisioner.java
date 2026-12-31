package com.aquasense.onboarding.application;

import com.aquasense.onboarding.domain.OnboardingRejectedException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Component
@Profile("!test")
@ConditionalOnProperty(name = "aquasense.onboarding.keycloak.admin.enabled", havingValue = "true")
public class RestKeycloakUserProvisioner implements KeycloakUserProvisioner {

    private static final Logger log = LoggerFactory.getLogger(RestKeycloakUserProvisioner.class);

    private final RestClient restClient;
    private final RestClient authClient;
    private final ObjectMapper objectMapper;
    private final String realm;
    private final String clientId;
    private final String clientSecret;

    private final Object tokenLock = new Object();
    private String accessToken;
    private Instant tokenExpiresAt = Instant.EPOCH;

    public RestKeycloakUserProvisioner(
            @Value("${aquasense.onboarding.keycloak.admin.base-url:http://localhost:8180}") String baseUrl,
            @Value("${aquasense.onboarding.keycloak.admin.client-id:aquasense-provisioning}") String clientId,
            @Value("${aquasense.onboarding.keycloak.admin.client-secret:}") String clientSecret,
            @Value("${aquasense.onboarding.keycloak.admin.realm:aquasense}") String realm,
            ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.authClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    @Override
    public ProvisionResult ensureUser(String phoneUsername, String email, String fullName, char[] password) {
        Optional<String> existing = findUserIdByUsername(phoneUsername);
        if (existing.isPresent()) {
            setPassword(existing.get(), password);
            return new ProvisionResult(existing.get(), false);
        }
        Map<String, Object> body = new HashMap<>();
        body.put("username", phoneUsername);
        body.put("enabled", true);
        body.put("email", email);
        body.put("emailVerified", email != null && !email.isBlank());
        String[] names = splitFullName(fullName);
        body.put("firstName", names[0]);
        body.put("lastName", names[1]);
        try {
            var response = authorized()
                    .post()
                    .uri("/admin/realms/{realm}/users", realm)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            if (response.getStatusCode().is2xxSuccessful()) {
                String id = userIdFromLocation(response.getHeaders().getLocation())
                        .or(() -> findUserIdByUsername(phoneUsername))
                        .orElseThrow(OnboardingRejectedException::new);
                setPassword(id, password);
                return new ProvisionResult(id, true);
            }
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 409) {
                String id = findUserIdByUsername(phoneUsername).orElseThrow(OnboardingRejectedException::new);
                setPassword(id, password);
                return new ProvisionResult(id, false);
            }
            log.warn("Keycloak user create failed with HTTP {}", ex.getStatusCode().value());
            throw new OnboardingRejectedException();
        } catch (RestClientException ex) {
            log.warn("Keycloak user create failed: {}", ex.getClass().getSimpleName());
            throw new OnboardingRejectedException();
        }
        throw new OnboardingRejectedException();
    }

    public static Optional<String> userIdFromLocation(URI location) {
        if (location == null || location.getPath() == null || location.getPath().isBlank()) {
            return Optional.empty();
        }
        String path = location.getPath();
        int slash = path.lastIndexOf('/');
        if (slash < 0 || slash == path.length() - 1) {
            return Optional.empty();
        }
        return Optional.of(path.substring(slash + 1));
    }

    public static String[] splitFullName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return new String[] {"Customer", "User"};
        }
        String trimmed = fullName.trim();
        int split = trimmed.lastIndexOf(' ');
        if (split < 0) {
            return new String[] {trimmed, trimmed};
        }
        String first = trimmed.substring(0, split).trim();
        String last = trimmed.substring(split + 1).trim();
        if (first.isBlank()) {
            first = last;
        }
        if (last.isBlank()) {
            last = first;
        }
        return new String[] {first, last};
    }

    @Override
    public void setPassword(String keycloakUserId, char[] password) {
        Map<String, Object> credential = Map.of(
                "type", "password",
                "temporary", false,
                "value", new String(password));
        try {
            authorized()
                    .put()
                    .uri("/admin/realms/{realm}/users/{id}/reset-password", realm, keycloakUserId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(credential)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            log.warn("Keycloak password update failed with HTTP {}", ex.getStatusCode().value());
            throw new OnboardingRejectedException();
        } catch (RestClientException ex) {
            log.warn("Keycloak password update failed: {}", ex.getClass().getSimpleName());
            throw new OnboardingRejectedException();
        }
    }

    @Override
    public void logoutAllSessions(String keycloakUserId) {
        try {
            authorized()
                    .post()
                    .uri("/admin/realms/{realm}/users/{id}/logout", realm, keycloakUserId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            log.warn("Keycloak session logout failed with HTTP {}", ex.getStatusCode().value());
            throw new OnboardingRejectedException();
        } catch (RestClientException ex) {
            log.warn("Keycloak session logout failed: {}", ex.getClass().getSimpleName());
            throw new OnboardingRejectedException();
        }
    }

    @Override
    public void assignRealmRole(String keycloakUserId, String roleName) {
        try {
            JsonNode role = authorized()
                    .get()
                    .uri("/admin/realms/{realm}/roles/{role}", realm, roleName)
                    .retrieve()
                    .body(JsonNode.class);
            if (role == null || role.get("id") == null || role.get("name") == null) {
                throw new OnboardingRejectedException();
            }
            authorized()
                    .post()
                    .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", realm, keycloakUserId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(java.util.List.of(Map.of(
                            "id", role.get("id").asText(),
                            "name", role.get("name").asText())))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            log.warn("Keycloak realm role assignment failed with HTTP {}", ex.getStatusCode().value());
            throw new OnboardingRejectedException();
        } catch (RestClientException ex) {
            log.warn("Keycloak realm role assignment failed: {}", ex.getClass().getSimpleName());
            throw new OnboardingRejectedException();
        }
    }

    @Override
    public Optional<String> findUserIdByUsername(String phoneUsername) {
        try {
            Optional<String> exact = findUserId(phoneUsername, true);
            if (exact.isPresent()) {
                return exact;
            }
            return findUserId(phoneUsername, false);
        } catch (RestClientResponseException ex) {
            log.warn("Keycloak user lookup failed with HTTP {}", ex.getStatusCode().value());
            throw new OnboardingRejectedException();
        } catch (RestClientException ex) {
            log.warn("Keycloak user lookup failed: {}", ex.getClass().getSimpleName());
            throw new OnboardingRejectedException();
        }
    }

    private Optional<String> findUserId(String phoneUsername, boolean exact) {
        JsonNode users = authorized()
                .get()
                .uri(uriBuilder -> uriBuilder
                        .path("/admin/realms/{realm}/users")
                        .queryParam("username", phoneUsername)
                        .queryParam("exact", exact)
                        .build(realm))
                .retrieve()
                .body(JsonNode.class);
        if (users == null || !users.isArray()) {
            return Optional.empty();
        }
        for (JsonNode user : users) {
            String username = user.path("username").asText("");
            if (phoneUsername.equals(username) && user.get("id") != null) {
                return Optional.of(user.get("id").asText());
            }
        }
        return Optional.empty();
    }

    private RestClient authorized() {
        return restClient.mutate()
                .defaultHeader("Authorization", "Bearer " + currentToken())
                .build();
    }

    private String currentToken() {
        synchronized (tokenLock) {
            if (accessToken != null && Instant.now().isBefore(tokenExpiresAt.minusSeconds(30))) {
                return accessToken;
            }
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "client_credentials");
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            JsonNode response;
            try {
                response = authClient
                        .post()
                        .uri("/realms/{realm}/protocol/openid-connect/token", realm)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve()
                        .body(JsonNode.class);
            } catch (RestClientResponseException ex) {
                throw new IllegalStateException("Keycloak service account token request failed");
            }
            if (response == null || response.get("access_token") == null) {
                throw new IllegalStateException("Keycloak service account token request failed");
            }
            accessToken = response.get("access_token").asText();
            long expiresIn = response.path("expires_in").asLong(60);
            tokenExpiresAt = Instant.now().plusSeconds(Math.max(expiresIn, 30));
            return accessToken;
        }
    }
}

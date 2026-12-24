package com.aquasense.onboarding.application;

import com.aquasense.onboarding.domain.OnboardingRejectedException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Component
@ConditionalOnProperty(name = "aquasense.onboarding.keycloak.admin.enabled", havingValue = "true")
public class RestKeycloakUserProvisioner implements KeycloakUserProvisioner {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String realm;

    public RestKeycloakUserProvisioner(
            @Value("${aquasense.onboarding.keycloak.admin.base-url:http://localhost:8180}") String baseUrl,
            @Value("${aquasense.onboarding.keycloak.admin.client-id:aquasense-provisioning}") String clientId,
            @Value("${aquasense.onboarding.keycloak.admin.client-secret:}") String clientSecret,
            @Value("${aquasense.onboarding.keycloak.admin.realm:aquasense}") String realm,
            ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.realm = realm;
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + obtainToken(baseUrl, clientId, clientSecret))
                .build();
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
        body.put("firstName", fullName);
        var response = restClient
                .post()
                .uri("/admin/realms/{realm}/users", realm)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
        if (response.getStatusCode().is2xxSuccessful()) {
            String id = findUserIdByUsername(phoneUsername).orElseThrow(OnboardingRejectedException::new);
            setPassword(id, password);
            return new ProvisionResult(id, true);
        }
        throw new OnboardingRejectedException();
    }

    @Override
    public void setPassword(String keycloakUserId, char[] password) {
        Map<String, Object> credential = Map.of(
                "type", "password",
                "temporary", false,
                "value", new String(password));
        restClient
                .put()
                .uri("/admin/realms/{realm}/users/{id}/reset-password", realm, keycloakUserId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(credential)
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public void logoutAllSessions(String keycloakUserId) {
        restClient
                .post()
                .uri("/admin/realms/{realm}/users/{id}/logout", realm, keycloakUserId)
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public Optional<String> findUserIdByUsername(String phoneUsername) {
        JsonNode users = restClient
                .get()
                .uri(uriBuilder -> uriBuilder
                        .path("/admin/realms/{realm}/users")
                        .queryParam("username", phoneUsername)
                        .queryParam("exact", true)
                        .build(realm))
                .retrieve()
                .body(JsonNode.class);
        if (users == null || !users.isArray() || users.isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(users.get(0).get("id")).map(JsonNode::asText);
    }

    private static String obtainToken(String baseUrl, String clientId, String clientSecret) {
        RestClient authClient = RestClient.create(baseUrl);
        var response = authClient
                .post()
                .uri("/realms/aquasense/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body("grant_type=client_credentials&client_id="
                        + clientId
                        + "&client_secret="
                        + clientSecret)
                .retrieve()
                .body(JsonNode.class);
        if (response == null || response.get("access_token") == null) {
            throw new IllegalStateException("Keycloak service account token request failed");
        }
        return response.get("access_token").asText();
    }
}
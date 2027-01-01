package com.aquasense.translation.application;

import com.aquasense.shared.security.Roles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class TranslationAccessContext {

    static final UUID DEV_PLACEHOLDER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final JdbcTemplate jdbcTemplate;

    public TranslationAccessContext(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UUID requireUserId(UUID tenantId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Authentication required");
        }
        Optional<UUID> resolved = resolveUserId(authentication);
        if (resolved.isPresent()) {
            return resolved.get();
        }
        String expected = Roles.tenantAuthority(tenantId);
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (expected.equals(authority.getAuthority())) {
                return DEV_PLACEHOLDER;
            }
        }
        throw new IllegalStateException("Authenticated user profile required");
    }

    private Optional<UUID> resolveUserId(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt) {
            Optional<UUID> bySubject = findByIdentityProviderId(jwt.getSubject());
            if (bySubject.isPresent()) {
                return bySubject;
            }
            return findByEmail(jwt.getClaimAsString("email"));
        }
        String principalName = authentication.getName();
        Optional<UUID> bySubject = findByIdentityProviderId(principalName);
        if (bySubject.isPresent()) {
            return bySubject;
        }
        if (principalName != null && principalName.contains("@")) {
            return findByEmail(principalName);
        }
        return Optional.empty();
    }

    private Optional<UUID> findByIdentityProviderId(String identityProviderId) {
        if (identityProviderId == null || identityProviderId.isBlank()) {
            return Optional.empty();
        }
        List<UUID> ids = jdbcTemplate.query(
                "SELECT id FROM users WHERE identity_provider_id = ?",
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                identityProviderId);
        return ids.stream().findFirst();
    }

    private Optional<UUID> findByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        List<UUID> ids = jdbcTemplate.query(
                "SELECT id FROM users WHERE lower(email) = lower(?)",
                (rs, rowNum) -> rs.getObject("id", UUID.class),
                email.trim());
        return ids.stream().findFirst();
    }
}

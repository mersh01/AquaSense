package com.aquasense.shared.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Maps Keycloak access-token claims ({@code realm_access.roles}, optional {@code roles}, OIDC scopes)
 * to Spring {@link GrantedAuthority} values ({@code ROLE_<name>} for realm/client roles).
 */
public class KeycloakJwtGrantedAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    private final JwtGrantedAuthoritiesConverter scopeAuthoritiesConverter = new JwtGrantedAuthoritiesConverter();

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>(scopeAuthoritiesConverter.convert(jwt));
        authorities.addAll(realmRoles(jwt));
        authorities.addAll(clientRoles(jwt));
        authorities.addAll(flatRolesClaim(jwt));
        return authorities;
    }

    private static Collection<GrantedAuthority> realmRoles(Jwt jwt) {
        Object realmAccess = jwt.getClaim("realm_access");
        if (!(realmAccess instanceof Map<?, ?> realmAccessMap)) {
            return List.of();
        }
        return roleNamesToAuthorities(realmAccessMap.get("roles"));
    }

    private static Collection<GrantedAuthority> clientRoles(Jwt jwt) {
        Object resourceAccess = jwt.getClaim("resource_access");
        if (!(resourceAccess instanceof Map<?, ?> clients)) {
            return List.of();
        }
        List<GrantedAuthority> authorities = new ArrayList<>();
        for (Object clientValue : clients.values()) {
            if (clientValue instanceof Map<?, ?> clientMap) {
                authorities.addAll(roleNamesToAuthorities(clientMap.get("roles")));
            }
        }
        return authorities;
    }

    private static Collection<GrantedAuthority> flatRolesClaim(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        if (roles == null || roles.isEmpty()) {
            return List.of();
        }
        return roleNamesToAuthorities(roles);
    }

    private static Collection<GrantedAuthority> roleNamesToAuthorities(Object rolesObject) {
        if (rolesObject == null) {
            return List.of();
        }
        List<String> names;
        if (rolesObject instanceof Collection<?> collection) {
            names = collection.stream().filter(String.class::isInstance).map(String.class::cast).toList();
        } else {
            return List.of();
        }
        if (names.isEmpty()) {
            return Collections.emptyList();
        }
        List<GrantedAuthority> authorities = new ArrayList<>(names.size());
        for (String role : names) {
            if (role == null || role.isBlank()) {
                continue;
            }
            String authority = role.startsWith("ROLE_") ? role : "ROLE_" + role;
            authorities.add(new SimpleGrantedAuthority(authority));
        }
        return authorities;
    }
}
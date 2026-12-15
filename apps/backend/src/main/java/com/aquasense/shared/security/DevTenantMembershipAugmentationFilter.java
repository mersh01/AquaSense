package com.aquasense.shared.security;

import com.aquasense.shared.tenant.TenantContextFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Development-only: grants {@code TENANT_{uuid}} for the request when the user has
 * {@code ROLE_DEV_TENANT_MEMBER} and {@link TenantContextFilter#TENANT_HEADER} is present.
 */
@Component
@ConditionalOnProperty(name = "aquasense.security.dev-users.enabled", havingValue = "true")
public class DevTenantMembershipAugmentationFilter extends OncePerRequestFilter {

    public static final String DEV_TENANT_MEMBER_ROLE = "ROLE_DEV_TENANT_MEMBER";

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String rawTenant = request.getHeader(TenantContextFilter.TENANT_HEADER);
        if (authentication != null
                && authentication.isAuthenticated()
                && rawTenant != null
                && !rawTenant.isBlank()
                && hasDevTenantMemberRole(authentication)) {
            try {
                UUID tenantId = UUID.fromString(rawTenant.trim());
                List<GrantedAuthority> authorities = new ArrayList<>(authentication.getAuthorities());
                String tenantAuthority = Roles.tenantAuthority(tenantId);
                if (authorities.stream().noneMatch(a -> a.getAuthority().equals(tenantAuthority))) {
                    authorities.add(new SimpleGrantedAuthority(tenantAuthority));
                }
                Authentication augmented = new UsernamePasswordAuthenticationToken(
                        authentication.getPrincipal(),
                        authentication.getCredentials(),
                        authorities);
                SecurityContextHolder.getContext().setAuthentication(augmented);
            } catch (IllegalArgumentException ignored) {
                // invalid header; tenant filter will respond with 400
            }
        }
        filterChain.doFilter(request, response);
    }

    private static boolean hasDevTenantMemberRole(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(DEV_TENANT_MEMBER_ROLE));
    }
}
package com.aquasense.organization.security;

import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.platform.api.TenantStatus;
import com.aquasense.shared.security.Roles;
import com.aquasense.shared.security.TenantAccessVerifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class OrganizationTenantAccessVerifier implements TenantAccessVerifier {

    private final TenantQueryApi tenantQueryApi;

    public OrganizationTenantAccessVerifier(TenantQueryApi tenantQueryApi) {
        this.tenantQueryApi = tenantQueryApi;
    }

    @Override
    public void verifyTenantAccess(UUID tenantId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required");
        }
        if (authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(Roles.PLATFORM_OPERATOR))) {
            throw new AccessDeniedException("Platform operators cannot access tenant business data");
        }
        String expected = Roles.tenantAuthority(tenantId);
        boolean member = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(expected));
        if (!member) {
            throw new AccessDeniedException("No access to requested tenant");
        }
        TenantStatus status = tenantQueryApi.getStatus(tenantId);
        if (status != TenantStatus.ACTIVE) {
            throw new AccessDeniedException("Tenant is not active");
        }
    }
}
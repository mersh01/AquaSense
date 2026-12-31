package com.aquasense.shared.tenant;

import com.aquasense.shared.security.TenantAccessVerifier;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Component
public class TenantContextFilter extends OncePerRequestFilter {

    public static final String TENANT_HEADER = "X-Tenant-ID";

    private final TenantAccessVerifier tenantAccessVerifier;

    public TenantContextFilter(TenantAccessVerifier tenantAccessVerifier) {
        this.tenantAccessVerifier = tenantAccessVerifier;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.startsWith("/api/v1/payments/callbacks/")) {
            return true;
        }
        // Profile and cross-tenant membership listing do not use X-Tenant-ID.
        if (path.equals("/api/v1/users/me") || path.equals("/api/v1/users/me/tenants")) {
            return true;
        }
        return !path.startsWith("/api/v1/organization-")
                && !path.startsWith("/api/v1/tenant/")
                && !path.startsWith("/api/v1/customers")
                && !path.startsWith("/api/v1/customer-accounts")
                && !path.startsWith("/api/v1/service-connections")
                && !path.startsWith("/api/v1/devices")
                && !path.startsWith("/api/v1/device-models")
                && !path.startsWith("/api/v1/device-installations")
                && !path.startsWith("/api/v1/telemetry")
                && !path.startsWith("/api/v1/billing-periods")
                && !path.startsWith("/api/v1/tariff-plans")
                && !path.startsWith("/api/v1/billing/")
                && !path.startsWith("/api/v1/payments")
                && !path.startsWith("/api/v1/inventory/")
                && !path.startsWith("/api/v1/maintenance/")
                && !path.startsWith("/api/v1/files")
                && !path.startsWith("/api/v1/support/")
                && !path.startsWith("/api/v1/alerts")
                && !path.startsWith("/api/v1/reports")
                && !path.startsWith("/api/v1/gis/")
                && !path.startsWith("/api/v1/audit-logs")
                && !path.startsWith("/api/v1/me/")
                && !path.startsWith("/api/v1/roles")
                && !path.startsWith("/api/v1/user-roles")
                && !path.startsWith("/api/v1/staff-invitations")
                && !path.startsWith("/api/v1/connection-registration-applications")
                && !path.startsWith("/api/v1/users/me/")
                && !path.startsWith("/api/v1/translations");
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        try {
            String raw = request.getHeader(TENANT_HEADER);
            if (raw == null || raw.isBlank()) {
                response.sendError(HttpStatus.BAD_REQUEST.value(), "Missing " + TENANT_HEADER);
                return;
            }
            UUID tenantId;
            try {
                tenantId = UUID.fromString(raw.trim());
            } catch (IllegalArgumentException ex) {
                response.sendError(HttpStatus.BAD_REQUEST.value(), "Invalid " + TENANT_HEADER);
                return;
            }
            // Set tenant context before access checks so RLS-aware membership queries can see rows.
            TenantContext.setTenantId(tenantId);
            try {
                tenantAccessVerifier.verifyTenantAccess(
                        tenantId, request.getRequestURI(), request.getMethod());
            } catch (AccessDeniedException ex) {
                response.sendError(HttpStatus.FORBIDDEN.value(), ex.getMessage());
                return;
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
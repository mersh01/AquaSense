package com.aquasense.shared.security;

import org.springframework.http.HttpMethod;

import java.util.regex.Pattern;

/**
 * Defines tenant API access permitted while a utility tenant is {@code SUSPENDED} (FR-TEN-002).
 * Suspension blocks routine operations; read-only billing/receivables and payment recording remain available for recovery.
 */
public final class SuspendedTenantRecoveryAccess {

    private static final Pattern PAYMENT_ALLOCATIONS =
            Pattern.compile("^/api/v1/payments/[0-9a-fA-F-]{36}/allocations$");

    private SuspendedTenantRecoveryAccess() {}

    public static boolean isPermitted(String requestPath, String httpMethod) {
        if (requestPath == null || httpMethod == null) {
            return false;
        }
        String path = requestPath.split("\\?")[0];
        String method = httpMethod.toUpperCase();

        if (HttpMethod.GET.matches(method)) {
            return path.startsWith("/api/v1/billing/")
                    || path.startsWith("/api/v1/billing-periods")
                    || path.startsWith("/api/v1/payments")
                    || path.startsWith("/api/v1/tariff-plans")
                    || path.startsWith("/api/v1/customers")
                    || path.startsWith("/api/v1/service-connections")
                    || path.startsWith("/api/v1/organization-")
                    || path.startsWith("/api/v1/me/")
                    || path.equals("/api/v1/users/me/permissions");
        }
        if (HttpMethod.POST.matches(method)) {
            if (path.equals("/api/v1/payments/manual")) {
                return true;
            }
            return PAYMENT_ALLOCATIONS.matcher(path).matches();
        }
        return false;
    }
}
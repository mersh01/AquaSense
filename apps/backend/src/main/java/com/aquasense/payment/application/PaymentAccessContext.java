package com.aquasense.payment.application;

import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.shared.security.Roles;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class PaymentAccessContext {

    static final UUID DEV_TENANT_ACCESS_USER_PLACEHOLDER =
            UUID.fromString("00000000-0000-0000-0000-000000000001");

    public static final String PAYMENT_CALLBACK_INTEGRATION_PRINCIPAL = "payment-callback-integration";

    static final UUID PAYMENT_CALLBACK_INTEGRATION_USER =
            UUID.fromString("00000000-0000-0000-0000-000000000002");

    private final UserIdentityApi userIdentityApi;

    public PaymentAccessContext(UserIdentityApi userIdentityApi) {
        this.userIdentityApi = userIdentityApi;
    }

    public UUID requireUserId(UUID tenantId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Authentication required");
        }
        Optional<UUID> resolved =
                userIdentityApi.resolveUserIdFromAuthenticationPrincipal(authentication.getName());
        if (resolved.isPresent()) {
            return resolved.get();
        }
        if (PAYMENT_CALLBACK_INTEGRATION_PRINCIPAL.equals(authentication.getName())) {
            return PAYMENT_CALLBACK_INTEGRATION_USER;
        }
        if (hasDevTenantAuthority(authentication, tenantId)) {
            return DEV_TENANT_ACCESS_USER_PLACEHOLDER;
        }
        throw new IllegalStateException("Authenticated user profile required");
    }

    private static boolean hasDevTenantAuthority(Authentication authentication, UUID tenantId) {
        String expected = Roles.tenantAuthority(tenantId);
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (expected.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
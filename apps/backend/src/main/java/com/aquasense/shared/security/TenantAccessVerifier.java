package com.aquasense.shared.security;

import java.util.UUID;

public interface TenantAccessVerifier {

    default void verifyTenantAccess(UUID tenantId) {
        verifyTenantAccess(tenantId, null, null);
    }

    void verifyTenantAccess(UUID tenantId, String requestPath, String httpMethod);
}
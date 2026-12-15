package com.aquasense.shared.security;

import java.util.UUID;

public interface TenantAccessVerifier {

    void verifyTenantAccess(UUID tenantId);
}
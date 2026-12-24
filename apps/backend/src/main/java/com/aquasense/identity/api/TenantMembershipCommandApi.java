package com.aquasense.identity.api;

import java.util.UUID;

public interface TenantMembershipCommandApi {

    void grantWithInitialRole(UUID tenantId, UUID userId, String initialRoleCode);

    void ensureActiveMembership(UUID tenantId, UUID userId);
}
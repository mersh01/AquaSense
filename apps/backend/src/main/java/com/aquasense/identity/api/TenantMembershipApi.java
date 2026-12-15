package com.aquasense.identity.api;

import java.util.UUID;

public interface TenantMembershipApi {

  boolean hasActiveMembership(UUID userId, UUID tenantId);
}
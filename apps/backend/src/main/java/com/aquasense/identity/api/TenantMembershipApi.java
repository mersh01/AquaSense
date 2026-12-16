package com.aquasense.identity.api;

import java.util.List;
import java.util.UUID;

public interface TenantMembershipApi {

    boolean hasActiveMembership(UUID userId, UUID tenantId);

    List<UUID> listActiveMemberUserIds(UUID tenantId);
}
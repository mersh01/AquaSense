package com.aquasense.authorization.api;

import java.util.UUID;

public interface RoleAssignmentCommandApi {

    UUID assignRole(
            UUID tenantId,
            UUID userId,
            UUID roleId,
            String accessScope,
            UUID organizationUnitId,
            UUID assignedBy);

    void assertCanAssignRole(UUID tenantId, UUID actingUserId, UUID roleId);
}
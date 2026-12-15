package com.aquasense.authorization.api;

import java.util.Set;
import java.util.UUID;

public interface AuthorizationApi {

    boolean userHasPermission(UUID userId, UUID tenantId, String permissionCode);

    Set<String> resolvePermissionCodes(UUID userId, UUID tenantId);

    void bootstrapTenantRoles(UUID tenantId);

    void assignDefaultMemberRole(UUID tenantId, UUID userId);
}
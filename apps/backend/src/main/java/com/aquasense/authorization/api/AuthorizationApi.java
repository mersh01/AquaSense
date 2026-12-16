package com.aquasense.authorization.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface AuthorizationApi {

    boolean userHasPermission(UUID userId, UUID tenantId, String permissionCode);

    boolean userHasPermissionForOrganizationUnit(
            UUID userId, UUID tenantId, String permissionCode, UUID organizationUnitId);

    List<UUID> listUserIdsWithPermissionForOrganizationUnit(
            UUID tenantId, String permissionCode, UUID organizationUnitId);

    Set<String> resolvePermissionCodes(UUID userId, UUID tenantId);

    void bootstrapTenantRoles(UUID tenantId);

    void assignDefaultMemberRole(UUID tenantId, UUID userId);
}
package com.aquasense.organization.api;

import java.util.UUID;

public interface OrganizationHierarchyApi {

    boolean unitExistsInTenant(UUID tenantId, UUID organizationUnitId);

    boolean isSameOrDescendant(UUID tenantId, UUID ancestorUnitId, UUID unitId);
}
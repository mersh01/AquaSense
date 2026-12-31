package com.aquasense.organization.api;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface OrganizationHierarchyApi {

    boolean unitExistsInTenant(UUID tenantId, UUID organizationUnitId);

    boolean isSameOrDescendant(UUID tenantId, UUID ancestorUnitId, UUID unitId);

    List<UUID> listChildUnitIds(UUID tenantId, UUID organizationUnitId);

    default List<UUID> collectSelfAndDescendantUnitIds(UUID tenantId, UUID organizationUnitId) {
        List<UUID> units = new ArrayList<>();
        units.add(organizationUnitId);
        units.addAll(listDescendantUnitIds(tenantId, organizationUnitId));
        return units;
    }

    List<UUID> listDescendantUnitIds(UUID tenantId, UUID organizationUnitId);

    List<UUID> listAllUnitIdsInTenant(UUID tenantId);

    Map<UUID, String> unitNames(UUID tenantId, Collection<UUID> organizationUnitIds);
}
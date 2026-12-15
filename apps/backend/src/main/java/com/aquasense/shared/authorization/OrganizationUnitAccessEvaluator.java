package com.aquasense.shared.authorization;

import java.util.List;
import java.util.UUID;

public interface OrganizationUnitAccessEvaluator {

    void assertCanRead(UUID userId, UUID tenantId, UUID organizationUnitId);

    void assertCanManage(UUID userId, UUID tenantId, UUID organizationUnitId);

    void assertTenantWideOrganizationManage(UUID userId, UUID tenantId);

    List<UUID> filterReadableUnits(UUID userId, UUID tenantId, List<UUID> organizationUnitIds);
}
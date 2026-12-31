package com.aquasense.customer.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped boundary lookup required by connection assignments and implemented by GIS. */
public interface ServiceBoundaryQueryApi {

    Optional<ServiceBoundaryInfo> findByTenantAndId(UUID tenantId, UUID serviceBoundaryId);

    Map<UUID, String> boundaryNames(UUID tenantId, Collection<UUID> serviceBoundaryIds);

    record ServiceBoundaryInfo(UUID id, UUID organizationUnitId, String name) {}
}

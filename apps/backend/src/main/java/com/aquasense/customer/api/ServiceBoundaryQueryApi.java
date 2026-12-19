package com.aquasense.customer.api;

import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped boundary lookup required by connection assignments and implemented by GIS. */
public interface ServiceBoundaryQueryApi {

    Optional<ServiceBoundaryInfo> findByTenantAndId(UUID tenantId, UUID serviceBoundaryId);

    record ServiceBoundaryInfo(UUID id, UUID organizationUnitId) {}
}

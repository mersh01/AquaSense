package com.aquasense.gis.api;

import java.util.Optional;
import java.util.UUID;

public interface ServiceBoundaryQueryApi {

    Optional<ServiceBoundaryInfo> findByTenantAndId(UUID tenantId, UUID serviceBoundaryId);

    record ServiceBoundaryInfo(UUID id, UUID organizationUnitId) {}
}
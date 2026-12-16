package com.aquasense.customer.api;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/** Cross-module access to service connection coordinates for map sync (FR-GIS-002). */
public interface ServiceConnectionLocationApi {

    Optional<ServiceConnectionMapSyncContext> findMapSyncContext(UUID tenantId, UUID serviceConnectionId);

    void updateServiceLocation(
            UUID serviceConnectionId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters);

    record ServiceConnectionMapSyncContext(
            UUID serviceConnectionId,
            String connectionNumber,
            UUID organizationUnitId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {}
}
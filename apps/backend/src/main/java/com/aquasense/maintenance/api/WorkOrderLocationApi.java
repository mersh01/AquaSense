package com.aquasense.maintenance.api;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface WorkOrderLocationApi {

    Optional<WorkOrderMapSyncContext> findMapSyncContext(UUID tenantId, UUID workOrderId);

    void updateSiteLocation(
            UUID workOrderId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters);

    record WorkOrderMapSyncContext(
            UUID workOrderId,
            String displayName,
            UUID organizationUnitId,
            BigDecimal latitude,
            BigDecimal longitude,
            String locationSource,
            BigDecimal accuracyMeters) {}
}
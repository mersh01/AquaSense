package com.aquasense.platform.api;

import java.util.UUID;

/**
 * Cross-module workload quota enforcement (FR-TEN-005).
 */
public interface TenantWorkloadQuotaApi {

    enum WorkloadResource {
        CUSTOMERS,
        SERVICE_CONNECTIONS,
        DEVICES,
        TENANT_MEMBERSHIPS
    }

    void assertCanAdd(UUID tenantId, WorkloadResource resource);

    TenantWorkloadSnapshot getSnapshot(UUID tenantId);

    TenantWorkloadLimits updateLimitsForTenant(UUID tenantId, TenantWorkloadLimits limits);
}
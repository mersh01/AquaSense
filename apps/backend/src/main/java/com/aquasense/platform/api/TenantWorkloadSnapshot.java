package com.aquasense.platform.api;

import java.util.List;
import java.util.UUID;

public record TenantWorkloadSnapshot(
        UUID tenantId,
        TenantWorkloadLimits limits,
        TenantWorkloadUsage usage,
        List<TenantWorkloadResourceHealth> resources) {}
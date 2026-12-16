package com.aquasense.platform.api;

/**
 * Platform-configurable caps. {@code null} limits are treated as unlimited.
 */
public record TenantWorkloadLimits(
        Integer maxCustomers,
        Integer maxServiceConnections,
        Integer maxDevices,
        Integer maxTenantMemberships
) {}
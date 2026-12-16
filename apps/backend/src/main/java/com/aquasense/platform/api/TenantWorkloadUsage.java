package com.aquasense.platform.api;

public record TenantWorkloadUsage(
        long customers, long serviceConnections, long devices, long tenantMemberships) {}
package com.aquasense.platform.api;

/**
 * Per-resource quota health for operators and tenant admins (FR-TEN-005).
 *
 * @param utilizationPercent {@code null} when the resource has no configured cap.
 */
public record TenantWorkloadResourceHealth(
        String resource,
        long usage,
        Integer limit,
        Double utilizationPercent,
        TenantWorkloadResourceStatus status) {}
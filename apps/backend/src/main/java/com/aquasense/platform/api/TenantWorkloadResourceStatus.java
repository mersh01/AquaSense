package com.aquasense.platform.api;

/** Quota utilization band for workload monitoring (FR-TEN-005). */
public enum TenantWorkloadResourceStatus {
    OK,
    NEAR_LIMIT,
    AT_LIMIT
}
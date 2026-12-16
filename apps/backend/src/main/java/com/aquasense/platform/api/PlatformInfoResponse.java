package com.aquasense.platform.api;

public record PlatformInfoResponse(
        String name,
        String version,
        String apiBasePath,
        boolean tenantLifecycleRequiresApproval
) {
}
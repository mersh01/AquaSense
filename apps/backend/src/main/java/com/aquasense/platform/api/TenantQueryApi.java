package com.aquasense.platform.api;

import java.util.UUID;

public interface TenantQueryApi {

    TenantStatus getStatus(UUID tenantId);

    boolean exists(UUID tenantId);
}
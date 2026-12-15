package com.aquasense.customer.api;

import java.util.Optional;
import java.util.UUID;

public interface ServiceConnectionQueryApi {

    Optional<ServiceConnectionRef> findConnection(UUID tenantId, UUID serviceConnectionId);

    record ServiceConnectionRef(UUID id, UUID organizationUnitId, String status) {}
}
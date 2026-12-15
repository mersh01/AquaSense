package com.aquasense.customer.api;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

public interface ServiceConnectionQueryApi {

    String STATUS_ACTIVE = "ACTIVE";

    Optional<ServiceConnectionRef> findConnection(UUID tenantId, UUID serviceConnectionId);

    Page<ServiceConnectionRef> listConnections(UUID tenantId, Pageable pageable, String status);

    record ServiceConnectionRef(
            UUID id,
            UUID customerId,
            UUID customerAccountId,
            UUID organizationUnitId,
            String status) {}
}
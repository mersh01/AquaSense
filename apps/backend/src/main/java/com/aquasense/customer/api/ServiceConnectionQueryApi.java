package com.aquasense.customer.api;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ServiceConnectionQueryApi {

    String STATUS_ACTIVE = "ACTIVE";

    Optional<ServiceConnectionRef> findConnection(UUID tenantId, UUID serviceConnectionId);

    /** Serialize decisions and device changes with service connection transfers. */
    Optional<ServiceConnectionRef> lockConnection(UUID tenantId, UUID serviceConnectionId);

    Page<ServiceConnectionRef> listConnections(UUID tenantId, Pageable pageable, String status);

    List<CustomerConnectionRef> listConnectionsForCustomer(UUID tenantId, UUID customerId);

    Set<UUID> findConnectionIdsInOrganizationUnits(UUID tenantId, Collection<UUID> organizationUnitIds);

    Set<UUID> findCustomerIdsInOrganizationUnits(UUID tenantId, Collection<UUID> organizationUnitIds);

    Map<UUID, String> connectionNumbers(UUID tenantId, Collection<UUID> connectionIds);

    record ServiceConnectionRef(
            UUID id,
            UUID customerId,
            UUID customerAccountId,
            UUID organizationUnitId,
            String status) {}

    record CustomerConnectionRef(
            UUID id,
            UUID customerId,
            UUID customerAccountId,
            UUID organizationUnitId,
            String connectionNumber,
            String serviceType,
            String status,
            String serviceAddress,
            Instant installedAt) {}
}
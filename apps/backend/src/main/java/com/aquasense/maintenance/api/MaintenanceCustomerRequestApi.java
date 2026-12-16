package com.aquasense.maintenance.api;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface MaintenanceCustomerRequestApi {

    CustomerServiceRequestRef createForConnection(
            UUID tenantId,
            UUID actorUserId,
            UUID serviceConnectionId,
            String issueType,
            String description,
            String priority);

    Page<CustomerServiceRequestRef> listForConnections(
            UUID tenantId, Collection<UUID> serviceConnectionIds, Pageable pageable);

    Optional<CustomerServiceRequestRef> findForConnections(
            UUID tenantId, UUID requestId, Collection<UUID> serviceConnectionIds);

    record CustomerServiceRequestRef(
            UUID id,
            UUID serviceConnectionId,
            String issueType,
            String description,
            String priority,
            String status,
            UUID workOrderId,
            String workOrderStatus,
            Instant workOrderScheduledAt,
            Instant workOrderCompletedAt,
            Instant createdAt,
            Instant updatedAt) {}
}

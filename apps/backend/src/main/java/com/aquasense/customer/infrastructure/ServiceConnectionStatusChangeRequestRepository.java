package com.aquasense.customer.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceConnectionStatusChangeRequestRepository
        extends JpaRepository<ServiceConnectionStatusChangeRequestEntity, UUID> {

    Optional<ServiceConnectionStatusChangeRequestEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndConnectionIdAndStatus(UUID tenantId, UUID connectionId, String status);

    List<ServiceConnectionStatusChangeRequestEntity> findByTenantIdAndConnectionIdOrderByRequestedAtDesc(
            UUID tenantId, UUID connectionId);

    List<ServiceConnectionStatusChangeRequestEntity> findByTenantIdAndStatusOrderByRequestedAtAsc(
            UUID tenantId, String status);
}
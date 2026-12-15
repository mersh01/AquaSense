package com.aquasense.customer.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ServiceConnectionRepository extends JpaRepository<ServiceConnectionEntity, UUID> {

    Page<ServiceConnectionEntity> findByTenantId(UUID tenantId, Pageable pageable);

    Page<ServiceConnectionEntity> findByTenantIdAndStatus(UUID tenantId, String status, Pageable pageable);

    Page<ServiceConnectionEntity> findByTenantIdAndCustomerId(UUID tenantId, UUID customerId, Pageable pageable);

    Optional<ServiceConnectionEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndConnectionNumber(UUID tenantId, String connectionNumber);
}
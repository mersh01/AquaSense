package com.aquasense.customer.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CustomerUserLinkRepository extends JpaRepository<CustomerUserLinkEntity, UUID> {

    Optional<CustomerUserLinkEntity> findByTenantIdAndUserIdAndStatus(
            UUID tenantId, UUID userId, String status);

    boolean existsByTenantIdAndUserId(UUID tenantId, UUID userId);
}
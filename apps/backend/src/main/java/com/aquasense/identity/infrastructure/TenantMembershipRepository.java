package com.aquasense.identity.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TenantMembershipRepository extends JpaRepository<TenantMembershipEntity, UUID> {

    boolean existsByTenantIdAndUserIdAndStatus(UUID tenantId, UUID userId, String status);
}
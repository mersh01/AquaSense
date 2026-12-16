package com.aquasense.identity.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantMembershipRepository extends JpaRepository<TenantMembershipEntity, UUID> {

    boolean existsByTenantIdAndUserIdAndStatus(UUID tenantId, UUID userId, String status);

    Optional<TenantMembershipEntity> findByTenantIdAndUserId(UUID tenantId, UUID userId);

    List<TenantMembershipEntity> findByUserIdAndStatus(UUID userId, String status);

    List<TenantMembershipEntity> findByTenantIdAndStatus(UUID tenantId, String status);
}
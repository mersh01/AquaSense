package com.aquasense.organization.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationLevelRepository extends JpaRepository<OrganizationLevelEntity, UUID> {

    List<OrganizationLevelEntity> findByTenantIdOrderByDepthAsc(UUID tenantId);

    Optional<OrganizationLevelEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);

    boolean existsByTenantIdAndDepth(UUID tenantId, int depth);
}
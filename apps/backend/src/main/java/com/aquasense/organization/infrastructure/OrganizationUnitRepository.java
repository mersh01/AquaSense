package com.aquasense.organization.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationUnitRepository extends JpaRepository<OrganizationUnitEntity, UUID> {

    List<OrganizationUnitEntity> findByTenantIdOrderByNameAsc(UUID tenantId);

    Optional<OrganizationUnitEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<OrganizationUnitEntity> findByTenantIdAndIdIn(UUID tenantId, java.util.Collection<UUID> ids);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);
}
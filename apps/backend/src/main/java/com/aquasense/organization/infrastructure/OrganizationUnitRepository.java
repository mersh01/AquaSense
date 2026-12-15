package com.aquasense.organization.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationUnitRepository extends JpaRepository<OrganizationUnitEntity, UUID> {

    List<OrganizationUnitEntity> findByTenantIdOrderByNameAsc(UUID tenantId);

    Optional<OrganizationUnitEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndCode(UUID tenantId, String code);
}
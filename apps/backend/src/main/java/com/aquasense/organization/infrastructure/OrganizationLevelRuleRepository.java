package com.aquasense.organization.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrganizationLevelRuleRepository extends JpaRepository<OrganizationLevelRuleEntity, UUID> {

    boolean existsByTenantIdAndParentLevelIdAndChildLevelId(
            UUID tenantId, UUID parentLevelId, UUID childLevelId);
}
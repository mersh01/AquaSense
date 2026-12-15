package com.aquasense.organization.application;

import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.organization.infrastructure.OrganizationHierarchyQueries;
import com.aquasense.organization.infrastructure.OrganizationUnitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OrganizationHierarchyService implements OrganizationHierarchyApi {

    private final OrganizationUnitRepository unitRepository;
    private final OrganizationHierarchyQueries hierarchyQueries;

    public OrganizationHierarchyService(
            OrganizationUnitRepository unitRepository, OrganizationHierarchyQueries hierarchyQueries) {
        this.unitRepository = unitRepository;
        this.hierarchyQueries = hierarchyQueries;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean unitExistsInTenant(UUID tenantId, UUID organizationUnitId) {
        return unitRepository.findByTenantIdAndId(tenantId, organizationUnitId).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSameOrDescendant(UUID tenantId, UUID ancestorUnitId, UUID unitId) {
        if (ancestorUnitId.equals(unitId)) {
            return true;
        }
        return hierarchyQueries.findDescendants(tenantId, ancestorUnitId).contains(unitId);
    }
}
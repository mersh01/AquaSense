package com.aquasense.organization.application;

import com.aquasense.organization.infrastructure.OrganizationHierarchyQueries;
import com.aquasense.organization.infrastructure.OrganizationLevelEntity;
import com.aquasense.organization.infrastructure.OrganizationLevelRepository;
import com.aquasense.organization.infrastructure.OrganizationLevelRuleRepository;
import com.aquasense.organization.infrastructure.OrganizationUnitEntity;
import com.aquasense.organization.infrastructure.OrganizationUnitRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class OrganizationUnitService {

    private final OrganizationUnitRepository unitRepository;
    private final OrganizationLevelRepository levelRepository;
    private final OrganizationLevelRuleRepository ruleRepository;
    private final OrganizationHierarchyQueries hierarchyQueries;

    public OrganizationUnitService(
            OrganizationUnitRepository unitRepository,
            OrganizationLevelRepository levelRepository,
            OrganizationLevelRuleRepository ruleRepository,
            OrganizationHierarchyQueries hierarchyQueries) {
        this.unitRepository = unitRepository;
        this.levelRepository = levelRepository;
        this.ruleRepository = ruleRepository;
        this.hierarchyQueries = hierarchyQueries;
    }

    public OrganizationUnitEntity createUnit(
            UUID levelId,
            UUID parentId,
            String name,
            String code,
            String description) {
        UUID tenantId = TenantContext.requireTenantId();
        if (unitRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw new OrganizationDomainException("Organization unit code already exists");
        }
        OrganizationLevelEntity level = levelRepository
                .findByTenantIdAndId(tenantId, levelId)
                .orElseThrow(() -> new OrganizationDomainException("Invalid organization level"));

        if (level.getDepth() == 1) {
            if (parentId != null) {
                throw new OrganizationDomainException("Root level units cannot have a parent");
            }
        } else {
            if (parentId == null) {
                throw new OrganizationDomainException("Parent unit is required for non-root levels");
            }
            OrganizationUnitEntity parent = unitRepository
                    .findByTenantIdAndId(tenantId, parentId)
                    .orElseThrow(() -> new OrganizationDomainException("Parent unit not found"));
            validateParentLevelRule(tenantId, parent.getLevelId(), levelId);
        }

        OrganizationUnitEntity unit = new OrganizationUnitEntity();
        unit.setTenantId(tenantId);
        unit.setLevelId(levelId);
        unit.setParentId(parentId);
        unit.setName(name);
        unit.setCode(code);
        unit.setDescription(description);
        unit.setStatus("ACTIVE");
        return unitRepository.save(unit);
    }

    @Transactional(readOnly = true)
    public List<OrganizationUnitEntity> listUnits() {
        UUID tenantId = TenantContext.requireTenantId();
        return unitRepository.findByTenantIdOrderByNameAsc(tenantId);
    }

    @Transactional(readOnly = true)
    public OrganizationUnitEntity getUnit(UUID unitId) {
        UUID tenantId = TenantContext.requireTenantId();
        return unitRepository
                .findByTenantIdAndId(tenantId, unitId)
                .orElseThrow(() -> new OrganizationDomainException("Organization unit not found"));
    }

    public OrganizationUnitEntity updateUnit(UUID unitId, String name, String description, String status) {
        OrganizationUnitEntity unit = getUnit(unitId);
        unit.setName(name);
        unit.setDescription(description);
        if (status != null) {
            if (!status.equals("ACTIVE") && !status.equals("INACTIVE")) {
                throw new OrganizationDomainException("Invalid unit status");
            }
            unit.setStatus(status);
        }
        return unit;
    }

    public OrganizationUnitEntity moveUnit(UUID unitId, UUID newParentId) {
        UUID tenantId = TenantContext.requireTenantId();
        OrganizationUnitEntity unit = getUnit(unitId);
        OrganizationLevelEntity level = levelRepository
                .findByTenantIdAndId(tenantId, unit.getLevelId())
                .orElseThrow(() -> new OrganizationDomainException("Invalid organization level"));
        if (level.getDepth() == 1) {
            throw new OrganizationDomainException("Root units cannot be moved under a parent");
        }
        if (newParentId == null) {
            throw new OrganizationDomainException("Parent unit is required");
        }
        if (hierarchyQueries.wouldCreateCycle(tenantId, unitId, newParentId)) {
            throw new OrganizationDomainException("Move would create a cycle");
        }
        OrganizationUnitEntity parent = unitRepository
                .findByTenantIdAndId(tenantId, newParentId)
                .orElseThrow(() -> new OrganizationDomainException("Parent unit not found"));
        validateParentLevelRule(tenantId, parent.getLevelId(), unit.getLevelId());
        unit.setParentId(newParentId);
        return unit;
    }

    @Transactional(readOnly = true)
    public List<UUID> children(UUID unitId) {
        UUID tenantId = TenantContext.requireTenantId();
        getUnit(unitId);
        return hierarchyQueries.findChildren(tenantId, unitId);
    }

    @Transactional(readOnly = true)
    public List<UUID> ancestors(UUID unitId) {
        UUID tenantId = TenantContext.requireTenantId();
        getUnit(unitId);
        return hierarchyQueries.findAncestors(tenantId, unitId);
    }

    @Transactional(readOnly = true)
    public List<UUID> descendants(UUID unitId) {
        UUID tenantId = TenantContext.requireTenantId();
        getUnit(unitId);
        return hierarchyQueries.findDescendants(tenantId, unitId);
    }

    private void validateParentLevelRule(UUID tenantId, UUID parentLevelId, UUID childLevelId) {
        boolean allowed = ruleRepository.existsByTenantIdAndParentLevelIdAndChildLevelId(
                tenantId, parentLevelId, childLevelId);
        if (!allowed) {
            throw new OrganizationDomainException("Parent level cannot contain child level");
        }
    }
}
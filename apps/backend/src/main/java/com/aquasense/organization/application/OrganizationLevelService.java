package com.aquasense.organization.application;

import com.aquasense.organization.infrastructure.OrganizationLevelEntity;
import com.aquasense.organization.infrastructure.OrganizationLevelRepository;
import com.aquasense.organization.infrastructure.OrganizationLevelRuleEntity;
import com.aquasense.organization.infrastructure.OrganizationLevelRuleRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class OrganizationLevelService {

    private final OrganizationLevelRepository levelRepository;
    private final OrganizationLevelRuleRepository ruleRepository;

    public OrganizationLevelService(
            OrganizationLevelRepository levelRepository,
            OrganizationLevelRuleRepository ruleRepository) {
        this.levelRepository = levelRepository;
        this.ruleRepository = ruleRepository;
    }

    public OrganizationLevelEntity createLevel(
            String name,
            String code,
            int depth,
            List<UUID> allowedParentLevelIds) {
        UUID tenantId = TenantContext.requireTenantId();
        if (levelRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw new OrganizationDomainException("Organization level code already exists");
        }
        if (levelRepository.existsByTenantIdAndDepth(tenantId, depth)) {
            throw new OrganizationDomainException("Organization depth already configured");
        }
        if (depth == 1) {
            if (allowedParentLevelIds != null && !allowedParentLevelIds.isEmpty()) {
                throw new OrganizationDomainException("Root level cannot have parent level rules");
            }
        } else if (allowedParentLevelIds == null || allowedParentLevelIds.isEmpty()) {
            throw new OrganizationDomainException("allowedParentLevelIds required for non-root levels");
        }
        OrganizationLevelEntity level = new OrganizationLevelEntity();
        level.setTenantId(tenantId);
        level.setName(name);
        level.setCode(code);
        level.setDepth(depth);
        levelRepository.save(level);

        if (allowedParentLevelIds != null) {
            for (UUID parentLevelId : allowedParentLevelIds) {
                OrganizationLevelEntity parent = levelRepository
                        .findByTenantIdAndId(tenantId, parentLevelId)
                        .orElseThrow(() -> new OrganizationDomainException("Invalid parent level"));
                if (parent.getDepth() + 1 != depth) {
                    throw new OrganizationDomainException("Parent level depth must be exactly one less than child");
                }
                if (!ruleRepository.existsByTenantIdAndParentLevelIdAndChildLevelId(
                        tenantId, parentLevelId, level.getId())) {
                    OrganizationLevelRuleEntity rule = new OrganizationLevelRuleEntity();
                    rule.setTenantId(tenantId);
                    rule.setParentLevelId(parentLevelId);
                    rule.setChildLevelId(level.getId());
                    ruleRepository.save(rule);
                }
            }
        }
        return level;
    }

    @Transactional(readOnly = true)
    public List<OrganizationLevelEntity> listLevels() {
        UUID tenantId = TenantContext.requireTenantId();
        return levelRepository.findByTenantIdOrderByDepthAsc(tenantId);
    }
}
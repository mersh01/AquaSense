package com.aquasense.billing.application;

import com.aquasense.billing.api.UnknownTariffPlanException;
import com.aquasense.billing.infrastructure.TariffPlanEntity;
import com.aquasense.billing.infrastructure.TariffPlanRepository;
import com.aquasense.billing.infrastructure.TariffRuleEntity;
import com.aquasense.billing.infrastructure.TariffRuleRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class TariffPlanManagementService {

    public static final String STATUS_ACTIVE = "ACTIVE";

    private final TariffPlanRepository tariffPlanRepository;
    private final TariffRuleRepository tariffRuleRepository;

    public TariffPlanManagementService(
            TariffPlanRepository tariffPlanRepository, TariffRuleRepository tariffRuleRepository) {
        this.tariffPlanRepository = tariffPlanRepository;
        this.tariffRuleRepository = tariffRuleRepository;
    }

    @Transactional(readOnly = true)
    public Page<TariffPlanEntity> list(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return tariffPlanRepository.findByTenantIdOrderByEffectiveFromDesc(tenantId, pageable);
    }

    @Transactional(readOnly = true)
    public TariffPlanWithRules get(UUID tariffPlanId) {
        UUID tenantId = TenantContext.requireTenantId();
        TariffPlanEntity plan = tariffPlanRepository
                .findByTenantIdAndId(tenantId, tariffPlanId)
                .orElseThrow(() -> new UnknownTariffPlanException(tariffPlanId));
        List<TariffRuleEntity> rules =
                tariffRuleRepository.findByTenantIdAndTariffPlanIdOrderByMinimumUsageAsc(tenantId, tariffPlanId);
        return new TariffPlanWithRules(plan, rules);
    }

    @Transactional
    public TariffPlanWithRules create(
            String name,
            String code,
            String description,
            Instant effectiveFrom,
            Instant effectiveUntil,
            BigDecimal unitPrice,
            BigDecimal fixedCharge) {
        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidTariffException("unitPrice must be zero or positive");
        }
        BigDecimal safeFixed = fixedCharge != null ? fixedCharge : BigDecimal.ZERO;
        if (safeFixed.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidTariffException("fixedCharge must be zero or positive");
        }
        UUID tenantId = TenantContext.requireTenantId();
        if (tariffPlanRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw new DuplicateTariffCodeException(code);
        }

        TariffPlanEntity plan = new TariffPlanEntity();
        plan.setTenantId(tenantId);
        plan.setName(name);
        plan.setCode(code);
        plan.setDescription(description);
        plan.setEffectiveFrom(effectiveFrom);
        plan.setEffectiveUntil(effectiveUntil);
        plan.setStatus(STATUS_ACTIVE);
        TariffPlanEntity savedPlan = tariffPlanRepository.save(plan);

        TariffRuleEntity rule = new TariffRuleEntity();
        rule.setTenantId(tenantId);
        rule.setTariffPlanId(savedPlan.getId());
        rule.setUnitPrice(unitPrice);
        rule.setFixedCharge(safeFixed);
        TariffRuleEntity savedRule = tariffRuleRepository.save(rule);
        return new TariffPlanWithRules(savedPlan, List.of(savedRule));
    }

    public record TariffPlanWithRules(TariffPlanEntity plan, List<TariffRuleEntity> rules) {}
}
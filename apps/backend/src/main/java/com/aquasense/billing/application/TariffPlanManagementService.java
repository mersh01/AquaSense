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
            BigDecimal fixedCharge,
            String customerClass) {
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
        plan.setCustomerClass(TariffCustomerClassSupport.normalize(customerClass));
        TariffPlanEntity savedPlan = tariffPlanRepository.save(plan);

        TariffRuleEntity rule = new TariffRuleEntity();
        rule.setTenantId(tenantId);
        rule.setTariffPlanId(savedPlan.getId());
        rule.setUnitPrice(unitPrice);
        rule.setFixedCharge(safeFixed);
        TariffRuleEntity savedRule = tariffRuleRepository.save(rule);
        return new TariffPlanWithRules(savedPlan, List.of(savedRule));
    }

    @Transactional
    public TariffPlanWithRules createTiered(
            String name,
            String code,
            String description,
            Instant effectiveFrom,
            Instant effectiveUntil,
            BigDecimal fixedCharge,
            String customerClass,
            List<TierDefinition> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            throw new InvalidTariffException("At least one tier is required");
        }
        BigDecimal safeFixed = fixedCharge != null ? fixedCharge : BigDecimal.ZERO;
        if (safeFixed.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidTariffException("fixedCharge must be zero or positive");
        }
        validateTierDefinitions(tiers);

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
        plan.setCustomerClass(TariffCustomerClassSupport.normalize(customerClass));
        TariffPlanEntity savedPlan = tariffPlanRepository.save(plan);

        List<TariffRuleEntity> savedRules = new java.util.ArrayList<>();
        for (int i = 0; i < tiers.size(); i++) {
            TierDefinition tier = tiers.get(i);
            TariffRuleEntity rule = new TariffRuleEntity();
            rule.setTenantId(tenantId);
            rule.setTariffPlanId(savedPlan.getId());
            rule.setMinimumUsage(tier.minimumUsage());
            rule.setMaximumUsage(tier.maximumUsage());
            rule.setUnitPrice(tier.unitPrice());
            rule.setFixedCharge(i == 0 ? safeFixed : BigDecimal.ZERO);
            rule.setCalculationType(TariffConsumptionChargeCalculator.CALCULATION_TIERED);
            savedRules.add(tariffRuleRepository.save(rule));
        }
        return new TariffPlanWithRules(savedPlan, savedRules);
    }

    private static void validateTierDefinitions(List<TierDefinition> tiers) {
        List<TierDefinition> ordered = tiers.stream()
                .sorted((a, b) -> a.minimumUsage().compareTo(b.minimumUsage()))
                .toList();
        if (ordered.getFirst().minimumUsage().compareTo(BigDecimal.ZERO) != 0) {
            throw new InvalidTariffException("First tier minimumUsage must be zero");
        }
        for (TierDefinition tier : ordered) {
            if (tier.unitPrice() == null || tier.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new InvalidTariffException("Each tier unitPrice must be zero or positive");
            }
            if (tier.maximumUsage() != null
                    && tier.maximumUsage().compareTo(tier.minimumUsage()) <= 0) {
                throw new InvalidTariffException("maximumUsage must be greater than minimumUsage when set");
            }
        }
        for (int i = 0; i < ordered.size() - 1; i++) {
            TierDefinition current = ordered.get(i);
            TierDefinition next = ordered.get(i + 1);
            if (current.maximumUsage() == null) {
                throw new InvalidTariffException("Only the final tier may omit maximumUsage");
            }
            if (current.maximumUsage().compareTo(next.minimumUsage()) != 0) {
                throw new InvalidTariffException("Tiers must be contiguous on usage boundaries");
            }
        }
        if (ordered.getLast().maximumUsage() != null) {
            throw new InvalidTariffException("Final tier must omit maximumUsage for an open-ended block");
        }
    }

    public record TierDefinition(BigDecimal minimumUsage, BigDecimal maximumUsage, BigDecimal unitPrice) {}

    public record TariffPlanWithRules(TariffPlanEntity plan, List<TariffRuleEntity> rules) {}
}
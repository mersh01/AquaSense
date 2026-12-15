package com.aquasense.billing.application;

import com.aquasense.billing.infrastructure.TariffRuleEntity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

/**
 * Applies linear or increasing-block (tiered) tariff rules to billable consumption volume.
 */
public final class TariffConsumptionChargeCalculator {

    public static final String CALCULATION_LINEAR = "LINEAR";
    public static final String CALCULATION_TIERED = "TIERED";

    private TariffConsumptionChargeCalculator() {}

    public static ConsumptionCharge compute(BigDecimal billableConsumption, List<TariffRuleEntity> rules) {
        if (rules == null || rules.isEmpty()) {
            throw new InvalidTariffException("Tariff plan has no calculation rules");
        }
        List<TariffRuleEntity> ordered =
                rules.stream().sorted(Comparator.comparing(TariffConsumptionChargeCalculator::tierMinimum)).toList();
        if (usesTieredCalculation(ordered)) {
            return computeTiered(billableConsumption, ordered);
        }
        TariffRuleEntity rule = ordered.getFirst();
        BigDecimal safeConsumption = nonNegative(billableConsumption);
        BigDecimal consumptionCharge = safeConsumption.multiply(rule.getUnitPrice());
        return new ConsumptionCharge(
                consumptionCharge,
                rule.getFixedCharge(),
                rule.getUnitPrice(),
                CALCULATION_LINEAR);
    }

    private static boolean usesTieredCalculation(List<TariffRuleEntity> ordered) {
        if (ordered.size() > 1) {
            return true;
        }
        return CALCULATION_TIERED.equals(ordered.getFirst().getCalculationType());
    }

    private static ConsumptionCharge computeTiered(BigDecimal billableConsumption, List<TariffRuleEntity> ordered) {
        BigDecimal remaining = nonNegative(billableConsumption);
        BigDecimal consumptionCharge = BigDecimal.ZERO;
        for (TariffRuleEntity rule : ordered) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal tierMin = tierMinimum(rule);
            BigDecimal tierMax = rule.getMaximumUsage();
            BigDecimal tierWidth;
            if (tierMax == null) {
                tierWidth = remaining;
            } else {
                tierWidth = tierMax.subtract(tierMin);
                if (tierWidth.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
            }
            BigDecimal volumeInTier = remaining.min(tierWidth);
            consumptionCharge = consumptionCharge.add(volumeInTier.multiply(rule.getUnitPrice()));
            remaining = remaining.subtract(volumeInTier);
        }
        BigDecimal fixedCharge = ordered.getFirst().getFixedCharge() != null
                ? ordered.getFirst().getFixedCharge()
                : BigDecimal.ZERO;
        BigDecimal effectiveUnitPrice = BigDecimal.ZERO;
        if (nonNegative(billableConsumption).compareTo(BigDecimal.ZERO) > 0) {
            effectiveUnitPrice = consumptionCharge
                    .divide(nonNegative(billableConsumption), 6, RoundingMode.HALF_UP);
        }
        return new ConsumptionCharge(consumptionCharge, fixedCharge, effectiveUnitPrice, CALCULATION_TIERED);
    }

    private static BigDecimal tierMinimum(TariffRuleEntity rule) {
        return rule.getMinimumUsage() != null ? rule.getMinimumUsage() : BigDecimal.ZERO;
    }

    private static BigDecimal nonNegative(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value.max(BigDecimal.ZERO);
    }

    public record ConsumptionCharge(
            BigDecimal consumptionCharge,
            BigDecimal fixedCharge,
            BigDecimal effectiveUnitPrice,
            String calculationType) {}
}
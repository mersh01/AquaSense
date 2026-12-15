package com.aquasense.billing;

import com.aquasense.billing.application.TariffConsumptionChargeCalculator;
import com.aquasense.billing.infrastructure.TariffRuleEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TariffConsumptionChargeCalculatorTest {

    @Test
    void linearSingleRule() {
        TariffRuleEntity rule = rule(0, null, "5", "2", TariffConsumptionChargeCalculator.CALCULATION_LINEAR);
        var result = TariffConsumptionChargeCalculator.compute(new BigDecimal("3"), List.of(rule));
        assertThat(result.consumptionCharge()).isEqualByComparingTo("15");
        assertThat(result.fixedCharge()).isEqualByComparingTo("2");
        assertThat(result.effectiveUnitPrice()).isEqualByComparingTo("5");
    }

    @Test
    void tieredIncreasingBlocks() {
        TariffRuleEntity low = rule(0, "10", "5", "2", TariffConsumptionChargeCalculator.CALCULATION_TIERED);
        TariffRuleEntity high = rule(10, null, "8", "0", TariffConsumptionChargeCalculator.CALCULATION_TIERED);
        var result = TariffConsumptionChargeCalculator.compute(new BigDecimal("15"), List.of(high, low));
        assertThat(result.consumptionCharge()).isEqualByComparingTo("90");
        assertThat(result.fixedCharge()).isEqualByComparingTo("2");
    }

    private static TariffRuleEntity rule(
            int min, String max, String unitPrice, String fixed, String calculationType) {
        TariffRuleEntity entity = new TariffRuleEntity();
        entity.setMinimumUsage(BigDecimal.valueOf(min));
        if (max != null) {
            entity.setMaximumUsage(new BigDecimal(max));
        }
        entity.setUnitPrice(new BigDecimal(unitPrice));
        entity.setFixedCharge(new BigDecimal(fixed));
        entity.setCalculationType(calculationType);
        return entity;
    }
}
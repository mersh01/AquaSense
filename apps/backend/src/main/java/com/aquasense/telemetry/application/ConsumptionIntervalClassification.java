package com.aquasense.telemetry.application;

import java.math.BigDecimal;

/**
 * Explicit cumulative-register rules until hardware-specific reset/rollover policies are confirmed (OQ-01).
 */
public enum ConsumptionIntervalClassification {
    VALID,
    ZERO_CONSUMPTION,
    NEGATIVE_DELTA;

    static ConsumptionIntervalClassification classify(BigDecimal delta) {
        int sign = delta.signum();
        if (sign < 0) {
            return NEGATIVE_DELTA;
        }
        if (sign == 0) {
            return ZERO_CONSUMPTION;
        }
        return VALID;
    }

    boolean billable() {
        return this == VALID || this == ZERO_CONSUMPTION;
    }
}
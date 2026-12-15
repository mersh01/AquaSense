package com.aquasense.telemetry.application;

import com.aquasense.platform.api.BillingPeriodQueryApi;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class TelemetryMeasuredRangeResolver {

    private final BillingPeriodQueryApi billingPeriodQueryApi;

    public TelemetryMeasuredRangeResolver(BillingPeriodQueryApi billingPeriodQueryApi) {
        this.billingPeriodQueryApi = billingPeriodQueryApi;
    }

    public MeasuredRange resolve(UUID billingPeriodId, Instant measuredFrom, Instant measuredTo) {
        if (billingPeriodId != null) {
            if (measuredFrom != null || measuredTo != null) {
                throw new IllegalArgumentException(
                        "Specify either billingPeriodId or measuredFrom/measuredTo, not both");
            }
            var window = billingPeriodQueryApi.requireMeasurementWindow(billingPeriodId);
            return new MeasuredRange(window.measuredFrom(), window.measuredTo(), billingPeriodId);
        }
        if (measuredFrom == null || measuredTo == null) {
            throw new IllegalArgumentException("measuredFrom and measuredTo are required when billingPeriodId is omitted");
        }
        if (measuredTo.isBefore(measuredFrom)) {
            throw new IllegalArgumentException("measuredTo must not be before measuredFrom");
        }
        return new MeasuredRange(measuredFrom, measuredTo, null);
    }

    public record MeasuredRange(Instant measuredFrom, Instant measuredTo, UUID billingPeriodId) {}
}
package com.aquasense.platform.api;

import java.time.Instant;
import java.util.UUID;

public interface BillingPeriodQueryApi {

    MeasurementWindow requireMeasurementWindow(UUID billingPeriodId);

    record MeasurementWindow(UUID billingPeriodId, String name, Instant measuredFrom, Instant measuredTo) {}
}
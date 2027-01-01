package com.aquasense.telemetry.application;

import com.aquasense.alert.api.AlertRaisingApi;
import com.aquasense.platform.api.TenantSettingsQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ConsumptionAnomalyDetectionService {

    private static final long MIN_SUSTAINED_LEAK_HOURS = 6L;

    private final TelemetryConsumptionIntervalService intervalService;
    private final TenantSettingsQueryApi tenantSettingsQueryApi;
    private final AlertRaisingApi alertRaisingApi;

    public ConsumptionAnomalyDetectionService(
            TelemetryConsumptionIntervalService intervalService,
            TenantSettingsQueryApi tenantSettingsQueryApi,
            AlertRaisingApi alertRaisingApi) {
        this.intervalService = intervalService;
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
        this.alertRaisingApi = alertRaisingApi;
    }

    @Transactional
    public AnomalyEvaluationResult evaluateDevice(UUID deviceId, Instant measuredFrom, Instant measuredTo) {
        UUID tenantId = TenantContext.requireTenantId();
        List<TelemetryConsumptionIntervalService.ConsumptionInterval> intervals =
                intervalService.intervalsForDevice(deviceId, measuredFrom, measuredTo);
        BigDecimal highThreshold = tenantSettingsQueryApi.resolveHighConsumptionThresholdM3(tenantId);
        BigDecimal leakMinFlowPerHour = tenantSettingsQueryApi.resolveLeakMinFlowM3PerHour(tenantId);

        List<AlertRaisingApi.RaisedAlertRef> raised = new ArrayList<>();
        for (var interval : intervals) {
            if (!interval.billable()) {
                continue;
            }
            BigDecimal consumption = interval.consumption();
            if (consumption.compareTo(highThreshold) >= 0) {
                raised.add(alertRaisingApi.raiseOrDeduplicate(
                        null,
                        "HIGH_CONSUMPTION",
                        "HIGH",
                        "high-consumption:" + deviceId + ":" + interval.periodEnd(),
                        "High water consumption detected",
                        String.format(
                                "Interval consumption %s %s (%s -> %s) exceeded threshold %s m3 (registers %s -> %s)",
                                consumption,
                                interval.unit(),
                                interval.periodStart(),
                                interval.periodEnd(),
                                highThreshold,
                                interval.startRegisterReading(),
                                interval.endRegisterReading()),
                        "DEVICE",
                        deviceId,
                        "alerts.highConsumptionTitle",
                        "alerts.highConsumptionDescription",
                        java.util.Map.of(
                                "consumption", consumption,
                                "unit", interval.unit(),
                                "periodStart", String.valueOf(interval.periodStart()),
                                "periodEnd", String.valueOf(interval.periodEnd()),
                                "threshold", highThreshold,
                                "startRegister", interval.startRegisterReading(),
                                "endRegister", interval.endRegisterReading())));
            }
            long hours = Duration.between(interval.periodStart(), interval.periodEnd()).toHours();
            if (hours >= MIN_SUSTAINED_LEAK_HOURS) {
                BigDecimal flowPerHour = consumption.divide(BigDecimal.valueOf(hours), 6, RoundingMode.HALF_UP);
                if (flowPerHour.compareTo(leakMinFlowPerHour) >= 0) {
                    raised.add(alertRaisingApi.raiseOrDeduplicate(
                            null,
                            "POTENTIAL_LEAK",
                            "MEDIUM",
                            "potential-leak:" + deviceId + ":" + interval.periodEnd(),
                            "Potential continuous leak detected",
                            String.format(
                                    "Sustained flow %s m3/h over %dh (%s -> %s) exceeded threshold %s m3/h",
                                    flowPerHour,
                                    hours,
                                    interval.periodStart(),
                                    interval.periodEnd(),
                                    leakMinFlowPerHour),
                            "DEVICE",
                            deviceId,
                            "alerts.potentialLeakTitle",
                            "alerts.potentialLeakDescription",
                            java.util.Map.of(
                                    "flowPerHour", flowPerHour,
                                    "hours", hours,
                                    "periodStart", String.valueOf(interval.periodStart()),
                                    "periodEnd", String.valueOf(interval.periodEnd()),
                                    "threshold", leakMinFlowPerHour)));
                }
            }
        }
        return new AnomalyEvaluationResult(
                deviceId,
                measuredFrom,
                measuredTo,
                highThreshold,
                leakMinFlowPerHour,
                intervals.size(),
                raised.size(),
                raised);
    }

    public record AnomalyEvaluationResult(
            UUID deviceId,
            Instant measuredFrom,
            Instant measuredTo,
            BigDecimal highConsumptionThresholdM3,
            BigDecimal leakMinFlowM3PerHour,
            int intervalsEvaluated,
            int alertsTriggered,
            List<AlertRaisingApi.RaisedAlertRef> alerts) {}
}

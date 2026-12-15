package com.aquasense.billing.application;

import com.aquasense.billing.infrastructure.TariffRuleEntity;
import com.aquasense.platform.api.BillingPeriodQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.telemetry.api.TelemetryConsumptionQueryApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

@Service
public class BillingChargeCalculationService {

    public static final int MONEY_SCALE = 2;

    private final BillingPeriodQueryApi billingPeriodQueryApi;
    private final TariffPlanManagementService tariffPlanManagementService;
    private final TelemetryConsumptionQueryApi telemetryConsumptionQueryApi;
    private final BillingDeviceScopeResolver deviceScopeResolver;
    private final BillingTaxPolicyService billingTaxPolicyService;

    public BillingChargeCalculationService(
            BillingPeriodQueryApi billingPeriodQueryApi,
            TariffPlanManagementService tariffPlanManagementService,
            TelemetryConsumptionQueryApi telemetryConsumptionQueryApi,
            BillingDeviceScopeResolver deviceScopeResolver,
            BillingTaxPolicyService billingTaxPolicyService) {
        this.billingPeriodQueryApi = billingPeriodQueryApi;
        this.tariffPlanManagementService = tariffPlanManagementService;
        this.telemetryConsumptionQueryApi = telemetryConsumptionQueryApi;
        this.deviceScopeResolver = deviceScopeResolver;
        this.billingTaxPolicyService = billingTaxPolicyService;
    }

    @Transactional(readOnly = true)
    public ChargePreview calculate(
            UUID tariffPlanId,
            UUID billingPeriodId,
            UUID deviceId,
            UUID serviceConnectionId) {
        UUID resolvedDeviceId = deviceScopeResolver.resolveDeviceId(deviceId, serviceConnectionId);
        BillingPeriodQueryApi.MeasurementWindow window =
                billingPeriodQueryApi.requireMeasurementWindow(billingPeriodId);
        TariffPlanManagementService.TariffPlanWithRules tariff =
                tariffPlanManagementService.get(tariffPlanId);
        ensureTariffEffective(tariff, window.measuredFrom(), window.measuredTo());

        if (tariff.rules().isEmpty()) {
            throw new InvalidTariffException("Tariff plan has no calculation rules");
        }
        TariffRuleEntity rule = tariff.rules().getFirst();

        TelemetryConsumptionQueryApi.BillableConsumptionSnapshot consumption =
                telemetryConsumptionQueryApi.billableTotalsForDevice(
                        resolvedDeviceId, window.measuredFrom(), window.measuredTo());

        BigDecimal consumptionCharge = consumption.billableConsumption().multiply(rule.getUnitPrice());
        BigDecimal subtotal = rule.getFixedCharge().add(consumptionCharge);
        BigDecimal roundedSubtotal = subtotal.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal fixedLine = rule.getFixedCharge().setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal consumptionLine = consumptionCharge.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        UUID tenantId = TenantContext.requireTenantId();
        BillingTaxPolicyService.VatComputation vat =
                billingTaxPolicyService.applyVat(tenantId, roundedSubtotal);

        return new ChargePreview(
                tariffPlanId,
                billingPeriodId,
                resolvedDeviceId,
                window.measuredFrom(),
                window.measuredTo(),
                consumption.unit(),
                consumption.billableConsumption(),
                rule.getUnitPrice(),
                rule.getFixedCharge(),
                roundedSubtotal,
                vat.vatRatePercent(),
                vat.taxAmount(),
                vat.totalAmount(),
                fixedLine,
                consumptionLine,
                tariff.plan().getCode(),
                tariff.plan().getName());
    }

    private static void ensureTariffEffective(
            TariffPlanManagementService.TariffPlanWithRules tariff,
            Instant windowStart,
            Instant windowEnd) {
        Instant effectiveFrom = tariff.plan().getEffectiveFrom();
        Instant effectiveUntil = tariff.plan().getEffectiveUntil();
        if (effectiveFrom.isAfter(windowEnd)
                || (effectiveUntil != null && effectiveUntil.isBefore(windowStart))) {
            throw new TariffNotEffectiveException(tariff.plan().getId());
        }
        if (!TariffPlanManagementService.STATUS_ACTIVE.equals(tariff.plan().getStatus())) {
            throw new TariffNotEffectiveException(tariff.plan().getId());
        }
    }

    public record ChargePreview(
            UUID tariffPlanId,
            UUID billingPeriodId,
            UUID deviceId,
            Instant measuredFrom,
            Instant measuredTo,
            String consumptionUnit,
            BigDecimal billableConsumption,
            BigDecimal unitPrice,
            BigDecimal fixedCharge,
            BigDecimal subtotal,
            BigDecimal vatRatePercent,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            BigDecimal fixedChargeAmount,
            BigDecimal consumptionChargeAmount,
            String tariffCode,
            String tariffName) {}
}
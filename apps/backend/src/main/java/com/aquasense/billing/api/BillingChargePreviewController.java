package com.aquasense.billing.api;

import com.aquasense.billing.application.BillingChargeCalculationService;
import com.aquasense.billing.application.BillingChargePreviewService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing")
public class BillingChargePreviewController {

    private final BillingChargePreviewService chargePreviewService;

    public BillingChargePreviewController(BillingChargePreviewService chargePreviewService) {
        this.chargePreviewService = chargePreviewService;
    }

    @GetMapping("/charge-preview")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.preview.read')")
    ChargePreviewResponse chargePreview(
            @RequestParam UUID tariffPlanId,
            @RequestParam UUID billingPeriodId,
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) UUID serviceConnectionId) {
        return ChargePreviewResponse.from(chargePreviewService.preview(
                tariffPlanId, billingPeriodId, deviceId, serviceConnectionId));
    }

    public record ChargePreviewResponse(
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
            String tariffCode,
            String tariffName) {
        static ChargePreviewResponse from(BillingChargeCalculationService.ChargePreview preview) {
            return new ChargePreviewResponse(
                    preview.tariffPlanId(),
                    preview.billingPeriodId(),
                    preview.deviceId(),
                    preview.measuredFrom(),
                    preview.measuredTo(),
                    preview.consumptionUnit(),
                    preview.billableConsumption(),
                    preview.unitPrice(),
                    preview.fixedCharge(),
                    preview.subtotal(),
                    preview.vatRatePercent(),
                    preview.taxAmount(),
                    preview.totalAmount(),
                    preview.tariffCode(),
                    preview.tariffName());
        }
    }
}
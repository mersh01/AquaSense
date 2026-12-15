package com.aquasense.billing.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class BillingChargePreviewService {

    private final BillingChargeCalculationService calculationService;

    public BillingChargePreviewService(BillingChargeCalculationService calculationService) {
        this.calculationService = calculationService;
    }

    @Transactional(readOnly = true)
    public BillingChargeCalculationService.ChargePreview preview(
            UUID tariffPlanId,
            UUID billingPeriodId,
            UUID deviceId,
            UUID serviceConnectionId) {
        return calculationService.calculate(tariffPlanId, billingPeriodId, deviceId, serviceConnectionId);
    }
}
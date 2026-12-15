package com.aquasense.billing.application;

import com.aquasense.platform.api.TenantSettingsQueryApi;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Service
public class BillingTaxPolicyService {

    private final TenantSettingsQueryApi tenantSettingsQueryApi;

    public BillingTaxPolicyService(TenantSettingsQueryApi tenantSettingsQueryApi) {
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
    }

    public VatComputation applyVat(UUID tenantId, BigDecimal taxableSubtotal) {
        BigDecimal rate = tenantSettingsQueryApi.resolveBillingVatRatePercent(tenantId);
        if (rate.compareTo(BigDecimal.ZERO) == 0) {
            return new VatComputation(rate, BigDecimal.ZERO, taxableSubtotal);
        }
        BigDecimal tax = taxableSubtotal
                .multiply(rate)
                .divide(BigDecimal.valueOf(100), BillingChargeCalculationService.MONEY_SCALE, RoundingMode.HALF_UP);
        return new VatComputation(rate, tax, taxableSubtotal.add(tax));
    }

    public record VatComputation(BigDecimal vatRatePercent, BigDecimal taxAmount, BigDecimal totalAmount) {}
}
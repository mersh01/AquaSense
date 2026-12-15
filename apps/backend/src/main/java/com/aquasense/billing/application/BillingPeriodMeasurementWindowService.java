package com.aquasense.billing.application;

import com.aquasense.platform.api.BillingPeriodQueryApi;
import com.aquasense.platform.api.UnknownBillingPeriodException;
import com.aquasense.billing.infrastructure.BillingPeriodEntity;
import com.aquasense.billing.infrastructure.BillingPeriodRepository;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

@Service
public class BillingPeriodMeasurementWindowService implements BillingPeriodQueryApi {

    private final BillingPeriodRepository billingPeriodRepository;
    private final TenantQueryApi tenantQueryApi;

    public BillingPeriodMeasurementWindowService(
            BillingPeriodRepository billingPeriodRepository, TenantQueryApi tenantQueryApi) {
        this.billingPeriodRepository = billingPeriodRepository;
        this.tenantQueryApi = tenantQueryApi;
    }

    @Override
    @Transactional(readOnly = true)
    public MeasurementWindow requireMeasurementWindow(UUID billingPeriodId) {
        UUID tenantId = TenantContext.requireTenantId();
        BillingPeriodEntity period = billingPeriodRepository
                .findByTenantIdAndId(tenantId, billingPeriodId)
                .orElseThrow(() -> new UnknownBillingPeriodException(billingPeriodId));
        ZoneId zone = ZoneId.of(tenantQueryApi.getTimezone(tenantId));
        Instant measuredFrom = period.getStartDate().atStartOfDay(zone).toInstant();
        Instant measuredTo = period.getEndDate().plusDays(1).atStartOfDay(zone).toInstant();
        return new MeasurementWindow(period.getId(), period.getName(), measuredFrom, measuredTo);
    }
}
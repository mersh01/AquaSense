package com.aquasense.billing.application;

import com.aquasense.platform.api.UnknownBillingPeriodException;
import com.aquasense.billing.infrastructure.BillingPeriodEntity;
import com.aquasense.billing.infrastructure.BillingPeriodRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
public class BillingPeriodManagementService {

    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_CLOSED = "CLOSED";

    private final BillingPeriodRepository billingPeriodRepository;

    public BillingPeriodManagementService(BillingPeriodRepository billingPeriodRepository) {
        this.billingPeriodRepository = billingPeriodRepository;
    }

    @Transactional(readOnly = true)
    public Page<BillingPeriodEntity> list(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return billingPeriodRepository.findByTenantIdOrderByStartDateDesc(tenantId, pageable);
    }

    @Transactional(readOnly = true)
    public BillingPeriodEntity get(UUID billingPeriodId) {
        UUID tenantId = TenantContext.requireTenantId();
        return billingPeriodRepository
                .findByTenantIdAndId(tenantId, billingPeriodId)
                .orElseThrow(() -> new UnknownBillingPeriodException(billingPeriodId));
    }

    @Transactional
    public BillingPeriodEntity create(String name, LocalDate startDate, LocalDate endDate) {
        if (endDate.isBefore(startDate)) {
            throw new InvalidBillingPeriodException("endDate must not be before startDate");
        }
        UUID tenantId = TenantContext.requireTenantId();
        BillingPeriodEntity entity = new BillingPeriodEntity();
        entity.setTenantId(tenantId);
        entity.setName(name);
        entity.setStartDate(startDate);
        entity.setEndDate(endDate);
        entity.setStatus(STATUS_OPEN);
        return billingPeriodRepository.save(entity);
    }

    @Transactional
    public BillingPeriodEntity close(UUID billingPeriodId) {
        BillingPeriodEntity entity = get(billingPeriodId);
        if (STATUS_CLOSED.equals(entity.getStatus())) {
            throw new BillingPeriodAlreadyClosedException(billingPeriodId);
        }
        entity.setStatus(STATUS_CLOSED);
        return billingPeriodRepository.save(entity);
    }
}
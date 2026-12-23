package com.aquasense.billing.application;

import com.aquasense.shared.tenant.TenantContext;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.UUID;

@Service
public class BillingBulkIssuanceJobAsyncExecutor {

    private final BillingBulkIssuanceJobService jobService;

    public BillingBulkIssuanceJobAsyncExecutor(BillingBulkIssuanceJobService jobService) {
        this.jobService = jobService;
    }

    @Async
    public void runJob(UUID tenantId, UUID jobId, LocalDate issueDate, LocalDate dueDate) {
        var previousTenant = TenantContext.getTenantId();
        try {
            TenantContext.setTenantId(tenantId);
            jobService.runJob(jobId, issueDate, dueDate, false);
        } finally {
            previousTenant.ifPresentOrElse(TenantContext::setTenantId, TenantContext::clear);
        }
    }

    @Async
    public void resumeJob(UUID tenantId, UUID jobId, LocalDate issueDate, LocalDate dueDate) {
        var previousTenant = TenantContext.getTenantId();
        try {
            TenantContext.setTenantId(tenantId);
            jobService.resumeJob(jobId, issueDate, dueDate, false);
        } finally {
            previousTenant.ifPresentOrElse(TenantContext::setTenantId, TenantContext::clear);
        }
    }
}
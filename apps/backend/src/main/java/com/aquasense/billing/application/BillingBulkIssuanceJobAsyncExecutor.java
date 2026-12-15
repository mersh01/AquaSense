package com.aquasense.billing.application;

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
    public void runJob(UUID jobId, LocalDate issueDate, LocalDate dueDate) {
        jobService.runJob(jobId, issueDate, dueDate, false);
    }
}
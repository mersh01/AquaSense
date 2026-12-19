package com.aquasense.billing.application;

import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobEntity;
import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobRepository;
import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobResultEntity;
import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobResultRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
public class BillingBulkIssuanceJobService {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_FAILED = "FAILED";

    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int DEFAULT_MAX_CONNECTIONS = 500;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_CONNECTIONS_CAP = 2000;

    private final BillingBulkIssuanceJobRepository jobRepository;
    private final BillingBulkIssuanceJobResultRepository resultRepository;
    private final BillingBulkInvoiceIssueService bulkInvoiceIssueService;
    private final BulkBillingTransaction transactions;

    public BillingBulkIssuanceJobService(
            BillingBulkIssuanceJobRepository jobRepository,
            BillingBulkIssuanceJobResultRepository resultRepository,
            BillingBulkInvoiceIssueService bulkInvoiceIssueService,
            BulkBillingTransaction transactions) {
        this.jobRepository = jobRepository;
        this.resultRepository = resultRepository;
        this.bulkInvoiceIssueService = bulkInvoiceIssueService;
        this.transactions = transactions;
    }

    public BillingBulkIssuanceJobEntity createJob(
            UUID tariffPlanId,
            UUID billingPeriodId,
            Integer pageSize,
            Integer maxConnections) {
        UUID tenantId = TenantContext.requireTenantId();
        int safePageSize = clampPageSize(pageSize);
        int safeMaxConnections = clampMaxConnections(maxConnections);

        BillingBulkIssuanceJobEntity created = transactions.execute(() -> {
            BillingBulkIssuanceJobEntity job = new BillingBulkIssuanceJobEntity();
            job.setTenantId(tenantId);
            job.setBillingPeriodId(billingPeriodId);
            job.setTariffPlanId(tariffPlanId);
            job.setStatus(STATUS_PENDING);
            job.setPageSize(safePageSize);
            job.setMaxConnections(safeMaxConnections);
            return jobRepository.save(job);
        });
        if (created == null) {
            throw new IllegalStateException("Failed to create bulk issuance job");
        }
        return created;
    }

    public BillingBulkIssuanceJobEntity createAndRun(
            UUID tariffPlanId,
            UUID billingPeriodId,
            Integer pageSize,
            Integer maxConnections,
            LocalDate issueDate,
            LocalDate dueDate) {
        BillingBulkIssuanceJobEntity job = createJob(tariffPlanId, billingPeriodId, pageSize, maxConnections);
        runJob(job.getId(), issueDate, dueDate, true);
        return get(job.getId());
    }

    public void runJob(UUID jobId, LocalDate issueDate, LocalDate dueDate, boolean propagateFailures) {
        BillingBulkIssuanceJobEntity job = claimPendingJob(jobId);
        if (job == null) {
            return;
        }
        try {
            runAllPages(job, issueDate, dueDate);
            markCompleted(jobId);
        } catch (RuntimeException ex) {
            markFailed(jobId, ex);
            if (propagateFailures) {
                throw ex;
            }
        }
    }

    public BillingBulkIssuanceJobEntity get(UUID jobId) {
        return transactions.execute(() -> requireJob(jobId));
    }

    private BillingBulkIssuanceJobEntity requireJob(UUID jobId) {
        return jobRepository
                .findByTenantIdAndId(TenantContext.requireTenantId(), jobId)
                .orElseThrow(() -> new UnknownBulkIssuanceJobException(jobId));
    }

    public Page<BillingBulkIssuanceJobResultEntity> listResults(UUID jobId, Pageable pageable) {
        return transactions.execute(() -> {
            UUID tenantId = requireJob(jobId).getTenantId();
            return resultRepository.findByTenantIdAndJobIdOrderByServiceConnectionIdAsc(tenantId, jobId, pageable);
        });
    }

    private void runAllPages(BillingBulkIssuanceJobEntity job, LocalDate issueDate, LocalDate dueDate) {
        UUID jobId = job.getId();
        int page = 0;
        int totalPages = 1;
        int remaining = job.getMaxConnections();
        while (page < totalPages && remaining > 0) {
            BillingBulkInvoiceIssueService.BulkIssueReport report = bulkInvoiceIssueService.bulkIssue(
                    job.getTariffPlanId(), job.getBillingPeriodId(), issueDate, dueDate,
                    PageRequest.of(page, job.getPageSize(), Sort.by("id")), remaining);
            totalPages = report.totalPages();
            transactions.executeWithoutResult(() -> {
                persistPageResults(jobId, job.getTenantId(), report);
                incrementJobCounters(jobId, report);
            });
            remaining -= report.results().size();
            page++;
        }
    }

    private void persistPageResults(
            UUID jobId,
            UUID tenantId,
            BillingBulkInvoiceIssueService.BulkIssueReport report) {
        for (BillingBulkInvoiceIssueService.BulkIssueConnectionResult row : report.results()) {
            BillingBulkIssuanceJobResultEntity entity = new BillingBulkIssuanceJobResultEntity();
            entity.setTenantId(tenantId);
            entity.setJobId(jobId);
            entity.setServiceConnectionId(row.serviceConnectionId());
            entity.setResultStatus(row.status());
            entity.setResultReason(row.reason());
            entity.setInvoiceId(row.invoiceId());
            entity.setInvoiceNumber(row.invoiceNumber());
            resultRepository.save(entity);
        }
    }

    private void incrementJobCounters(UUID jobId, BillingBulkInvoiceIssueService.BulkIssueReport report) {
        BillingBulkIssuanceJobEntity job = requireJob(jobId);
        job.setTotalConnectionPages(report.totalPages());
        job.setConnectionsProcessed(job.getConnectionsProcessed() + report.results().size());
        job.setIssuedCount(job.getIssuedCount() + report.issuedCount());
        job.setSkippedCount(job.getSkippedCount() + report.skippedCount());
        job.setFailedCount(job.getFailedCount() + report.failedCount());
        jobRepository.save(job);
    }

    private BillingBulkIssuanceJobEntity claimPendingJob(UUID jobId) {
        return transactions.execute(() -> {
            BillingBulkIssuanceJobEntity job = jobRepository
                    .findForUpdateByTenantIdAndId(TenantContext.requireTenantId(), jobId)
                    .orElseThrow(() -> new UnknownBulkIssuanceJobException(jobId));
            if (!STATUS_PENDING.equals(job.getStatus())) {
                return null;
            }
            job.setStatus(STATUS_RUNNING);
            job.setStartedAt(Instant.now());
            return job;
        });
    }

    private void markCompleted(UUID jobId) {
        transactions.executeWithoutResult(() -> {
            BillingBulkIssuanceJobEntity job = requireJob(jobId);
            job.setStatus(STATUS_COMPLETED);
            job.setCompletedAt(Instant.now());
            jobRepository.save(job);
        });
    }

    private void markFailed(UUID jobId, RuntimeException ex) {
        transactions.executeWithoutResult(() -> {
            BillingBulkIssuanceJobEntity job = requireJob(jobId);
            job.setStatus(STATUS_FAILED);
            job.setLastError(truncateError(ex.getMessage()));
            job.setCompletedAt(Instant.now());
            jobRepository.save(job);
        });
    }

    private static int clampPageSize(Integer pageSize) {
        int value = pageSize != null ? pageSize : DEFAULT_PAGE_SIZE;
        return Math.min(Math.max(value, 1), MAX_PAGE_SIZE);
    }

    private static int clampMaxConnections(Integer maxConnections) {
        int value = maxConnections != null ? maxConnections : DEFAULT_MAX_CONNECTIONS;
        return Math.min(Math.max(value, 1), MAX_CONNECTIONS_CAP);
    }

    private static String truncateError(String message) {
        if (message == null) {
            return "Unknown error";
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
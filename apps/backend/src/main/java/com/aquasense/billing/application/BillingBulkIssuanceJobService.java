package com.aquasense.billing.application;

import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobEntity;
import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobRepository;
import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobResultEntity;
import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobResultRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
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
    private final TransactionTemplate transactionTemplate;

    public BillingBulkIssuanceJobService(
            BillingBulkIssuanceJobRepository jobRepository,
            BillingBulkIssuanceJobResultRepository resultRepository,
            BillingBulkInvoiceIssueService bulkInvoiceIssueService,
            TransactionTemplate transactionTemplate) {
        this.jobRepository = jobRepository;
        this.resultRepository = resultRepository;
        this.bulkInvoiceIssueService = bulkInvoiceIssueService;
        this.transactionTemplate = transactionTemplate;
    }

    public BillingBulkIssuanceJobEntity createJob(
            UUID tariffPlanId,
            UUID billingPeriodId,
            Integer pageSize,
            Integer maxConnections) {
        UUID tenantId = TenantContext.requireTenantId();
        int safePageSize = clampPageSize(pageSize);
        int safeMaxConnections = clampMaxConnections(maxConnections);

        BillingBulkIssuanceJobEntity created = transactionTemplate.execute(status -> {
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
        BillingBulkIssuanceJobEntity job =
                jobRepository.findById(jobId).orElseThrow(() -> new UnknownBulkIssuanceJobException(jobId));
        UUID tenantId = job.getTenantId();
        Optional<UUID> previousTenant = TenantContext.getTenantId();
        TenantContext.setTenantId(tenantId);
        try {
            markRunning(jobId);
            runAllPages(
                    jobId,
                    job.getTariffPlanId(),
                    job.getBillingPeriodId(),
                    job.getPageSize(),
                    job.getMaxConnections(),
                    issueDate,
                    dueDate);
            markCompleted(jobId);
        } catch (RuntimeException ex) {
            markFailed(jobId, ex);
            if (propagateFailures) {
                throw ex;
            }
        } finally {
            if (previousTenant.isPresent()) {
                TenantContext.setTenantId(previousTenant.get());
            } else {
                TenantContext.clear();
            }
        }
    }

    @Transactional(readOnly = true)
    public BillingBulkIssuanceJobEntity get(UUID jobId) {
        UUID tenantId = TenantContext.requireTenantId();
        return jobRepository
                .findByTenantIdAndId(tenantId, jobId)
                .orElseThrow(() -> new UnknownBulkIssuanceJobException(jobId));
    }

    @Transactional(readOnly = true)
    public Page<BillingBulkIssuanceJobResultEntity> listResults(UUID jobId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        get(jobId);
        return resultRepository.findByTenantIdAndJobIdOrderByServiceConnectionIdAsc(tenantId, jobId, pageable);
    }

    private void runAllPages(
            UUID jobId,
            UUID tariffPlanId,
            UUID billingPeriodId,
            int pageSize,
            int maxConnections,
            LocalDate issueDate,
            LocalDate dueDate) {
        int page = 0;
        int totalPages = 1;
        while (page < totalPages) {
            BillingBulkIssuanceJobEntity job = get(jobId);
            if (job.getConnectionsProcessed() >= maxConnections) {
                break;
            }
            BillingBulkInvoiceIssueService.BulkIssueReport report = bulkInvoiceIssueService.bulkIssue(
                    tariffPlanId, billingPeriodId, issueDate, dueDate, PageRequest.of(page, pageSize));
            if (page == 0) {
                totalPages = report.totalPages();
                final int connectionPages = totalPages;
                transactionTemplate.executeWithoutResult(
                        status -> updateTotalPages(jobId, connectionPages));
            }
            transactionTemplate.executeWithoutResult(status -> {
                persistPageResults(jobId, job.getTenantId(), report);
                incrementJobCounters(jobId, report);
            });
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
        BillingBulkIssuanceJobEntity job = jobRepository.findById(jobId).orElseThrow();
        job.setConnectionsProcessed(job.getConnectionsProcessed() + report.results().size());
        job.setIssuedCount(job.getIssuedCount() + report.issuedCount());
        job.setSkippedCount(job.getSkippedCount() + report.skippedCount());
        job.setFailedCount(job.getFailedCount() + report.failedCount());
        jobRepository.save(job);
    }

    private void updateTotalPages(UUID jobId, int totalPages) {
        BillingBulkIssuanceJobEntity job = jobRepository.findById(jobId).orElseThrow();
        job.setTotalConnectionPages(totalPages);
        jobRepository.save(job);
    }

    private void markRunning(UUID jobId) {
        transactionTemplate.executeWithoutResult(status -> {
            BillingBulkIssuanceJobEntity job = jobRepository.findById(jobId).orElseThrow();
            job.setStatus(STATUS_RUNNING);
            job.setStartedAt(Instant.now());
            jobRepository.save(job);
        });
    }

    private void markCompleted(UUID jobId) {
        transactionTemplate.executeWithoutResult(status -> {
            BillingBulkIssuanceJobEntity job = jobRepository.findById(jobId).orElseThrow();
            job.setStatus(STATUS_COMPLETED);
            job.setCompletedAt(Instant.now());
            jobRepository.save(job);
        });
    }

    private void markFailed(UUID jobId, RuntimeException ex) {
        transactionTemplate.executeWithoutResult(status -> {
            BillingBulkIssuanceJobEntity job = jobRepository.findById(jobId).orElseThrow();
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
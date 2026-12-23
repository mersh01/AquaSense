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

import java.time.Duration;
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
    static final Duration HEARTBEAT_STALE_THRESHOLD = Duration.ofMinutes(5);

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
        executeJob(jobId, issueDate, dueDate, propagateFailures, false);
    }

    public void resumeJob(UUID jobId, LocalDate issueDate, LocalDate dueDate, boolean propagateFailures) {
        executeJob(jobId, issueDate, dueDate, propagateFailures, true);
    }

    private void executeJob(
            UUID jobId,
            LocalDate issueDate,
            LocalDate dueDate,
            boolean propagateFailures,
            boolean resumeOnly) {
        BillingBulkIssuanceJobEntity job = claimRunnableJob(jobId, resumeOnly);
        if (job == null) {
            if (resumeOnly) {
                throw new BulkIssuanceJobNotResumableException(jobId);
            }
            return;
        }
        UUID workerId = job.getActiveWorkerId();
        try {
            runAllPages(job, issueDate, dueDate, workerId);
            markCompleted(jobId, workerId);
        } catch (BulkIssuanceJobSupersededException ex) {
            if (propagateFailures) {
                throw ex;
            }
        } catch (RuntimeException ex) {
            markFailed(jobId, workerId, ex);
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

    private void runAllPages(
            BillingBulkIssuanceJobEntity job, LocalDate issueDate, LocalDate dueDate, UUID workerId) {
        UUID jobId = job.getId();
        int page = job.getNextPageIndex();
        int totalPages = Math.max(job.getTotalConnectionPages() != null ? job.getTotalConnectionPages() : 1, page + 1);
        int remaining = job.getMaxConnections() - job.getConnectionsProcessed();
        while (page < totalPages && remaining > 0) {
            int currentPage = page;
            BillingBulkInvoiceIssueService.BulkIssueReport report = bulkInvoiceIssueService.bulkIssue(
                    job.getTariffPlanId(), job.getBillingPeriodId(), issueDate, dueDate,
                    PageRequest.of(currentPage, job.getPageSize(), Sort.by("id")), remaining);
            totalPages = report.totalPages();
            transactions.executeWithoutResult(() -> {
                PagePersistSummary summary = persistPageResults(jobId, job.getTenantId(), report);
                incrementJobCounters(jobId, workerId, report.totalPages(), currentPage + 1, summary);
            });
            remaining -= report.results().size();
            page++;
        }
    }

    private PagePersistSummary persistPageResults(
            UUID jobId,
            UUID tenantId,
            BillingBulkInvoiceIssueService.BulkIssueReport report) {
        int connections = 0;
        int issued = 0;
        int skipped = 0;
        int failed = 0;
        for (BillingBulkInvoiceIssueService.BulkIssueConnectionResult row : report.results()) {
            if (resultRepository.existsByTenantIdAndJobIdAndServiceConnectionId(
                    tenantId, jobId, row.serviceConnectionId())) {
                continue;
            }
            BillingBulkIssuanceJobResultEntity entity = new BillingBulkIssuanceJobResultEntity();
            entity.setTenantId(tenantId);
            entity.setJobId(jobId);
            entity.setServiceConnectionId(row.serviceConnectionId());
            entity.setResultStatus(row.status());
            entity.setResultReason(row.reason());
            entity.setInvoiceId(row.invoiceId());
            entity.setInvoiceNumber(row.invoiceNumber());
            resultRepository.save(entity);
            connections++;
            switch (row.status()) {
                case BillingBulkInvoiceIssueService.RESULT_ISSUED -> issued++;
                case BillingBulkInvoiceIssueService.RESULT_SKIPPED -> skipped++;
                case BillingBulkInvoiceIssueService.RESULT_FAILED -> failed++;
                default -> {
                }
            }
        }
        return new PagePersistSummary(connections, issued, skipped, failed);
    }

    private void incrementJobCounters(
            UUID jobId,
            UUID workerId,
            int totalPages,
            int nextPageIndex,
            PagePersistSummary summary) {
        BillingBulkIssuanceJobEntity job = requireJob(jobId);
        if (workerId == null || !workerId.equals(job.getActiveWorkerId())) {
            throw new BulkIssuanceJobSupersededException(jobId);
        }
        job.setTotalConnectionPages(totalPages);
        job.setConnectionsProcessed(job.getConnectionsProcessed() + summary.connections());
        job.setIssuedCount(job.getIssuedCount() + summary.issued());
        job.setSkippedCount(job.getSkippedCount() + summary.skipped());
        job.setFailedCount(job.getFailedCount() + summary.failed());
        job.setNextPageIndex(nextPageIndex);
        job.setLastHeartbeatAt(Instant.now());
        jobRepository.save(job);
    }

    private BillingBulkIssuanceJobEntity claimRunnableJob(UUID jobId, boolean resumeOnly) {
        return transactions.execute(() -> {
            BillingBulkIssuanceJobEntity job = jobRepository
                    .findForUpdateByTenantIdAndId(TenantContext.requireTenantId(), jobId)
                    .orElseThrow(() -> new UnknownBulkIssuanceJobException(jobId));
            if (STATUS_PENDING.equals(job.getStatus())) {
                job.setStatus(STATUS_RUNNING);
                job.setStartedAt(Instant.now());
                job.setActiveWorkerId(UUID.randomUUID());
                job.setLastHeartbeatAt(Instant.now());
                job.setLastError(null);
                return jobRepository.save(job);
            }
            if (resumeOnly && STATUS_RUNNING.equals(job.getStatus()) && isStale(job)) {
                job.setActiveWorkerId(UUID.randomUUID());
                job.setLastHeartbeatAt(Instant.now());
                job.setLastError(null);
                return jobRepository.save(job);
            }
            return null;
        });
    }

    private record PagePersistSummary(int connections, int issued, int skipped, int failed) {}

    private static boolean isStale(BillingBulkIssuanceJobEntity job) {
        Instant probe = job.getLastHeartbeatAt() != null ? job.getLastHeartbeatAt() : job.getStartedAt();
        if (probe == null) {
            return true;
        }
        return probe.isBefore(Instant.now().minus(HEARTBEAT_STALE_THRESHOLD));
    }

    private void markCompleted(UUID jobId, UUID workerId) {
        transactions.executeWithoutResult(() -> {
            BillingBulkIssuanceJobEntity job = requireJob(jobId);
            if (workerId == null || !workerId.equals(job.getActiveWorkerId())) {
                throw new BulkIssuanceJobSupersededException(jobId);
            }
            job.setStatus(STATUS_COMPLETED);
            job.setCompletedAt(Instant.now());
            job.setLastHeartbeatAt(Instant.now());
            jobRepository.save(job);
        });
    }

    private void markFailed(UUID jobId, UUID workerId, RuntimeException ex) {
        transactions.executeWithoutResult(() -> {
            BillingBulkIssuanceJobEntity job = requireJob(jobId);
            if (workerId == null || !workerId.equals(job.getActiveWorkerId())) {
                throw new BulkIssuanceJobSupersededException(jobId);
            }
            job.setStatus(STATUS_FAILED);
            job.setLastError(truncateError(ex.getMessage()));
            job.setCompletedAt(Instant.now());
            job.setLastHeartbeatAt(Instant.now());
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
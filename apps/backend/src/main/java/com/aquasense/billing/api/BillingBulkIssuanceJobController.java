package com.aquasense.billing.api;

import com.aquasense.billing.application.BillingBulkIssuanceJobAsyncExecutor;
import com.aquasense.billing.application.BillingBulkIssuanceJobService;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobEntity;
import com.aquasense.billing.infrastructure.BillingBulkIssuanceJobResultEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing/bulk-issuance-jobs")
public class BillingBulkIssuanceJobController {

    private static final int MAX_PAGE_SIZE = 100;

    private final BillingBulkIssuanceJobService jobService;
    private final BillingBulkIssuanceJobAsyncExecutor asyncExecutor;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;

    public BillingBulkIssuanceJobController(
            BillingBulkIssuanceJobService jobService,
            BillingBulkIssuanceJobAsyncExecutor asyncExecutor,
            ServiceConnectionQueryApi serviceConnectionQueryApi) {
        this.jobService = jobService;
        this.asyncExecutor = asyncExecutor;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.issue')")
    BulkIssuanceJobResponse create(@Valid @RequestBody CreateBulkIssuanceJobRequest request) {
        if (Boolean.TRUE.equals(request.asyncJob())) {
            BillingBulkIssuanceJobEntity job = jobService.createJob(
                    request.tariffPlanId(),
                    request.billingPeriodId(),
                    request.pageSize(),
                    request.maxConnections());
            asyncExecutor.runJob(job.getTenantId(), job.getId(), request.issueDate(), request.dueDate());
            return BulkIssuanceJobResponse.from(job);
        }
        BillingBulkIssuanceJobEntity job = jobService.createAndRun(
                request.tariffPlanId(),
                request.billingPeriodId(),
                request.pageSize(),
                request.maxConnections(),
                request.issueDate(),
                request.dueDate());
        return BulkIssuanceJobResponse.from(job);
    }

    @GetMapping("/{jobId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.read')")
    BulkIssuanceJobResponse get(@PathVariable UUID jobId) {
        return BulkIssuanceJobResponse.from(jobService.get(jobId));
    }

    @PostMapping("/{jobId}/resume")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.issue')")
    BulkIssuanceJobResponse resume(
            @PathVariable UUID jobId, @Valid @RequestBody(required = false) ResumeBulkIssuanceJobRequest request) {
        LocalDate issueDate = request != null ? request.issueDate() : null;
        LocalDate dueDate = request != null ? request.dueDate() : null;
        if (request != null && Boolean.TRUE.equals(request.asyncJob())) {
            asyncExecutor.resumeJob(TenantContext.requireTenantId(), jobId, issueDate, dueDate);
            return BulkIssuanceJobResponse.from(jobService.get(jobId));
        }
        jobService.resumeJob(jobId, issueDate, dueDate, true);
        return BulkIssuanceJobResponse.from(jobService.get(jobId));
    }

    @GetMapping("/{jobId}/results")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.read')")
    PagedBulkIssuanceJobResultsResponse results(
            @PathVariable UUID jobId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<BillingBulkIssuanceJobResultEntity> resultPage =
                jobService.listResults(jobId, PageRequest.of(page, safeSize));
        var numbers = serviceConnectionQueryApi.connectionNumbers(
                TenantContext.requireTenantId(),
                resultPage.getContent().stream().map(BillingBulkIssuanceJobResultEntity::getServiceConnectionId).toList());
        return PagedBulkIssuanceJobResultsResponse.from(resultPage, numbers);
    }

    public record CreateBulkIssuanceJobRequest(
            @NotNull UUID tariffPlanId,
            @NotNull UUID billingPeriodId,
            Integer pageSize,
            Integer maxConnections,
            LocalDate issueDate,
            LocalDate dueDate,
            Boolean asyncJob) {}

    public record ResumeBulkIssuanceJobRequest(LocalDate issueDate, LocalDate dueDate, Boolean asyncJob) {}

    public record BulkIssuanceJobResponse(
            UUID id,
            UUID billingPeriodId,
            UUID tariffPlanId,
            String status,
            int pageSize,
            int maxConnections,
            int connectionsProcessed,
            int issuedCount,
            int skippedCount,
            int failedCount,
            Integer totalConnectionPages,
            String lastError,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt) {

        static BulkIssuanceJobResponse from(BillingBulkIssuanceJobEntity job) {
            return new BulkIssuanceJobResponse(
                    job.getId(),
                    job.getBillingPeriodId(),
                    job.getTariffPlanId(),
                    job.getStatus(),
                    job.getPageSize(),
                    job.getMaxConnections(),
                    job.getConnectionsProcessed(),
                    job.getIssuedCount(),
                    job.getSkippedCount(),
                    job.getFailedCount(),
                    job.getTotalConnectionPages(),
                    job.getLastError(),
                    job.getCreatedAt(),
                    job.getStartedAt(),
                    job.getCompletedAt());
        }
    }

    public record BulkIssuanceJobResultResponse(
            UUID id,
            UUID serviceConnectionId,
            String resultStatus,
            String resultReason,
            UUID invoiceId,
            String invoiceNumber,
            String connectionNumber) {

        static BulkIssuanceJobResultResponse from(
                BillingBulkIssuanceJobResultEntity entity, java.util.Map<UUID, String> connectionNumbers) {
            return new BulkIssuanceJobResultResponse(
                    entity.getId(),
                    entity.getServiceConnectionId(),
                    entity.getResultStatus(),
                    entity.getResultReason(),
                    entity.getInvoiceId(),
                    entity.getInvoiceNumber(),
                    connectionNumbers.get(entity.getServiceConnectionId()));
        }
    }

    public record PagedBulkIssuanceJobResultsResponse(
            List<BulkIssuanceJobResultResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {

        static PagedBulkIssuanceJobResultsResponse from(
                Page<BillingBulkIssuanceJobResultEntity> page, java.util.Map<UUID, String> connectionNumbers) {
            return new PagedBulkIssuanceJobResultsResponse(
                    page.getContent().stream()
                            .map(entity -> BulkIssuanceJobResultResponse.from(entity, connectionNumbers))
                            .toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }
}
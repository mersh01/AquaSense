package com.aquasense.billing.api;

import com.aquasense.billing.application.BillingBulkInvoiceIssueService;
import com.aquasense.billing.application.BillingInvoiceAdjustmentService;
import com.aquasense.billing.application.BillingInvoiceCancellationService;
import com.aquasense.billing.application.BillingInvoiceIssueService;
import com.aquasense.billing.application.BillingInvoiceQueryService;
import com.aquasense.billing.infrastructure.InvoiceAdjustmentEntity;
import com.aquasense.billing.infrastructure.InvoiceEntity;
import com.aquasense.billing.infrastructure.InvoiceItemEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/billing/invoices")
public class InvoiceController {

    private static final int MAX_PAGE_SIZE = 100;

    private final BillingInvoiceIssueService issueService;
    private final BillingBulkInvoiceIssueService bulkIssueService;
    private final BillingInvoiceCancellationService cancellationService;
    private final BillingInvoiceAdjustmentService adjustmentService;
    private final BillingInvoiceQueryService queryService;

    public InvoiceController(
            BillingInvoiceIssueService issueService,
            BillingBulkInvoiceIssueService bulkIssueService,
            BillingInvoiceCancellationService cancellationService,
            BillingInvoiceAdjustmentService adjustmentService,
            BillingInvoiceQueryService queryService) {
        this.issueService = issueService;
        this.bulkIssueService = bulkIssueService;
        this.cancellationService = cancellationService;
        this.adjustmentService = adjustmentService;
        this.queryService = queryService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.issue')")
    InvoiceDetailResponse issue(@Valid @RequestBody IssueInvoiceRequest request) {
        var issued = issueService.issue(
                request.tariffPlanId(),
                request.billingPeriodId(),
                request.serviceConnectionId(),
                request.issueDate(),
                request.dueDate(),
                request.replacesInvoiceId());
        return InvoiceDetailResponse.from(queryService.get(issued.invoice().getId()));
    }

    @PostMapping("/bulk-issue")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.issue')")
    BulkIssueReportResponse bulkIssue(@Valid @RequestBody BulkIssueInvoiceRequest request) {
        int page = request.page() != null ? Math.max(request.page(), 0) : 0;
        int rawSize = request.size() != null ? request.size() : 50;
        int safeSize = Math.min(Math.max(rawSize, 1), MAX_PAGE_SIZE);
        var report = bulkIssueService.bulkIssue(
                request.tariffPlanId(),
                request.billingPeriodId(),
                request.issueDate(),
                request.dueDate(),
                PageRequest.of(page, safeSize));
        return BulkIssueReportResponse.from(report);
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.read')")
    PagedInvoiceResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID billingPeriodId,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) String q) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<BillingInvoiceQueryService.InvoiceListSummary> result = queryService.list(
                billingPeriodId,
                customerId,
                q,
                PageRequest.of(page, safeSize, Sort.by("createdAt").descending()));
        return PagedInvoiceResponse.from(result);
    }

    @GetMapping("/{invoiceId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.read')")
    InvoiceDetailResponse get(@PathVariable UUID invoiceId) {
        return InvoiceDetailResponse.from(queryService.get(invoiceId));
    }

    @GetMapping("/{invoiceId}/adjustments")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.read')")
    List<InvoiceAdjustmentResponse> listAdjustments(@PathVariable UUID invoiceId) {
        return adjustmentService.listForInvoice(invoiceId).stream()
                .map(InvoiceAdjustmentResponse::from)
                .toList();
    }

    @PostMapping("/{invoiceId}/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.adjust')")
    InvoiceAdjustmentResponse createAdjustment(
            @PathVariable UUID invoiceId, @Valid @RequestBody CreateInvoiceAdjustmentRequest request) {
        return InvoiceAdjustmentResponse.from(adjustmentService.apply(
                invoiceId, request.adjustmentType(), request.amount(), request.reason()));
    }

    @PostMapping("/{invoiceId}/adjustments/{adjustmentId}/approve")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.adjust.approve')")
    InvoiceAdjustmentResponse approveAdjustment(
            @PathVariable UUID invoiceId, @PathVariable UUID adjustmentId) {
        return InvoiceAdjustmentResponse.from(adjustmentService.approve(invoiceId, adjustmentId));
    }

    @PostMapping("/{invoiceId}/adjustments/{adjustmentId}/reject")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.adjust.approve')")
    InvoiceAdjustmentResponse rejectAdjustment(
            @PathVariable UUID invoiceId,
            @PathVariable UUID adjustmentId,
            @Valid @RequestBody RejectInvoiceAdjustmentRequest request) {
        return InvoiceAdjustmentResponse.from(
                adjustmentService.reject(invoiceId, adjustmentId, request.reason()));
    }

    @PostMapping("/{invoiceId}/cancel")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('billing.invoice.cancel')")
    InvoiceDetailResponse cancel(
            @PathVariable UUID invoiceId, @Valid @RequestBody CancelInvoiceRequest request) {
        cancellationService.cancel(invoiceId, request.reason());
        return InvoiceDetailResponse.from(queryService.get(invoiceId));
    }

    public record CreateInvoiceAdjustmentRequest(
            @NotBlank String adjustmentType, @NotNull BigDecimal amount, @NotBlank @Size(max = 500) String reason) {}

    public record RejectInvoiceAdjustmentRequest(@NotBlank @Size(max = 500) String reason) {}

    public record IssueInvoiceRequest(
            @NotNull UUID tariffPlanId,
            @NotNull UUID billingPeriodId,
            @NotNull UUID serviceConnectionId,
            LocalDate issueDate,
            LocalDate dueDate,
            UUID replacesInvoiceId) {}

    public record CancelInvoiceRequest(@NotBlank @Size(max = 500) String reason) {}

    public record PagedInvoiceResponse(
            List<InvoiceSummaryResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {

        static PagedInvoiceResponse from(Page<BillingInvoiceQueryService.InvoiceListSummary> page) {
            return new PagedInvoiceResponse(
                    page.getContent().stream().map(InvoiceSummaryResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    public record InvoiceSummaryResponse(
            UUID id,
            String invoiceNumber,
            UUID billingPeriodId,
            UUID serviceConnectionId,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal balanceDue,
            String currencyCode,
            String status,
            Instant createdAt) {

        static InvoiceSummaryResponse from(BillingInvoiceQueryService.InvoiceListSummary summary) {
            InvoiceEntity entity = summary.invoice();
            return new InvoiceSummaryResponse(
                    entity.getId(),
                    entity.getInvoiceNumber(),
                    entity.getBillingPeriodId(),
                    entity.getServiceConnectionId(),
                    entity.getIssueDate(),
                    entity.getDueDate(),
                    entity.getTotalAmount(),
                    entity.getPaidAmount(),
                    summary.balanceDue(),
                    entity.getCurrencyCode(),
                    entity.getStatus(),
                    entity.getCreatedAt());
        }
    }

    public record InvoiceDetailResponse(
            UUID id,
            String invoiceNumber,
            UUID customerId,
            UUID customerAccountId,
            UUID serviceConnectionId,
            UUID billingPeriodId,
            UUID deviceId,
            UUID tariffPlanId,
            UUID replacesInvoiceId,
            LocalDate issueDate,
            LocalDate dueDate,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal vatRatePercent,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            String currencyCode,
            String status,
            String tariffCode,
            String tariffName,
            String billingPeriodName,
            String connectionNumber,
            String replacesInvoiceNumber,
            String consumptionUnit,
            BigDecimal billableConsumption,
            BigDecimal unitPrice,
            BigDecimal fixedCharge,
            Instant measuredFrom,
            Instant measuredTo,
            Instant createdAt,
            Instant cancelledAt,
            String cancellationReason,
            BigDecimal balanceDue,
            List<InvoiceItemResponse> items,
            List<InvoiceAdjustmentResponse> adjustments) {

        static InvoiceDetailResponse from(BillingInvoiceQueryService.InvoiceWithItems detail) {
            InvoiceEntity invoice = detail.invoice();
            List<InvoiceAdjustmentEntity> safeAdjustments =
                    detail.adjustments() != null ? detail.adjustments() : List.of();
            return new InvoiceDetailResponse(
                    invoice.getId(),
                    invoice.getInvoiceNumber(),
                    invoice.getCustomerId(),
                    invoice.getCustomerAccountId(),
                    invoice.getServiceConnectionId(),
                    invoice.getBillingPeriodId(),
                    invoice.getDeviceId(),
                    invoice.getTariffPlanId(),
                    invoice.getReplacesInvoiceId(),
                    invoice.getIssueDate(),
                    invoice.getDueDate(),
                    invoice.getSubtotal(),
                    invoice.getTaxAmount(),
                    invoice.getVatRatePercent(),
                    invoice.getTotalAmount(),
                    invoice.getPaidAmount(),
                    invoice.getCurrencyCode(),
                    invoice.getStatus(),
                    invoice.getTariffCode(),
                    invoice.getTariffName(),
                    detail.billingPeriodName(),
                    detail.connectionNumber(),
                    detail.replacesInvoiceNumber(),
                    invoice.getConsumptionUnit(),
                    invoice.getBillableConsumption(),
                    invoice.getUnitPrice(),
                    invoice.getFixedCharge(),
                    invoice.getMeasuredFrom(),
                    invoice.getMeasuredTo(),
                    invoice.getCreatedAt(),
                    invoice.getCancelledAt(),
                    invoice.getCancellationReason(),
                    BillingInvoiceAdjustmentService.computeBalanceDue(invoice, safeAdjustments),
                    detail.items().stream().map(InvoiceItemResponse::from).toList(),
                    safeAdjustments.stream().map(InvoiceAdjustmentResponse::from).toList());
        }
    }

    public record InvoiceAdjustmentResponse(
            UUID id,
            String adjustmentType,
            BigDecimal amount,
            String reason,
            String status,
            UUID createdByUserId,
            Instant createdAt,
            UUID approvedByUserId,
            Instant approvedAt,
            UUID rejectedByUserId,
            Instant rejectedAt,
            String rejectionReason) {

        static InvoiceAdjustmentResponse from(InvoiceAdjustmentEntity entity) {
            return new InvoiceAdjustmentResponse(
                    entity.getId(),
                    entity.getAdjustmentType(),
                    entity.getAmount(),
                    entity.getReason(),
                    entity.getStatus(),
                    entity.getCreatedByUserId(),
                    entity.getCreatedAt(),
                    entity.getApprovedByUserId(),
                    entity.getApprovedAt(),
                    entity.getRejectedByUserId(),
                    entity.getRejectedAt(),
                    entity.getRejectionReason());
        }
    }

    public record InvoiceItemResponse(
            UUID id,
            int lineNumber,
            String description,
            BigDecimal quantity,
            BigDecimal unitPrice,
            BigDecimal amount,
            String itemType) {

        static InvoiceItemResponse from(InvoiceItemEntity entity) {
            return new InvoiceItemResponse(
                    entity.getId(),
                    entity.getLineNumber(),
                    entity.getDescription(),
                    entity.getQuantity(),
                    entity.getUnitPrice(),
                    entity.getAmount(),
                    entity.getItemType());
        }
    }

    public record BulkIssueInvoiceRequest(
            @NotNull UUID tariffPlanId,
            @NotNull UUID billingPeriodId,
            LocalDate issueDate,
            LocalDate dueDate,
            Integer page,
            Integer size) {}

    public record BulkIssueReportResponse(
            UUID billingPeriodId,
            String billingPeriodName,
            UUID tariffPlanId,
            int page,
            int size,
            long totalConnections,
            int totalPages,
            int issuedCount,
            int skippedCount,
            int failedCount,
            List<BulkIssueConnectionResultResponse> results) {

        static BulkIssueReportResponse from(BillingBulkInvoiceIssueService.BulkIssueReport report) {
            return new BulkIssueReportResponse(
                    report.billingPeriodId(),
                    report.billingPeriodName(),
                    report.tariffPlanId(),
                    report.page(),
                    report.size(),
                    report.totalConnections(),
                    report.totalPages(),
                    report.issuedCount(),
                    report.skippedCount(),
                    report.failedCount(),
                    report.results().stream().map(BulkIssueConnectionResultResponse::from).toList());
        }
    }

    public record BulkIssueConnectionResultResponse(
            UUID serviceConnectionId,
            String status,
            String reason,
            UUID invoiceId,
            String invoiceNumber,
            String connectionNumber) {

        static BulkIssueConnectionResultResponse from(BillingBulkInvoiceIssueService.BulkIssueConnectionResult row) {
            return new BulkIssueConnectionResultResponse(
                    row.serviceConnectionId(),
                    row.status(),
                    row.reason(),
                    row.invoiceId(),
                    row.invoiceNumber(),
                    row.connectionNumber());
        }
    }
}
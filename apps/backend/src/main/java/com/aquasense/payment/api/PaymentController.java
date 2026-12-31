package com.aquasense.payment.api;

import com.aquasense.billing.api.BillingInvoiceQueryApi;
import com.aquasense.billing.api.BillingReceivablesQueryApi;
import com.aquasense.payment.application.ManualPaymentRecordingService;
import com.aquasense.payment.application.PaymentAllocationService;
import com.aquasense.payment.application.FinancialLedgerService;
import com.aquasense.payment.application.PaymentCollectionSummaryService;
import com.aquasense.payment.application.PaymentRefundService;
import com.aquasense.payment.application.PaymentStatementReconciliationService;
import com.aquasense.payment.infrastructure.FinancialLedgerEntryEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import com.aquasense.payment.application.PaymentTransactionQueryService;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.payment.infrastructure.PaymentAllocationEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private static final int MAX_PAGE_SIZE = 100;

    private final ManualPaymentRecordingService manualPaymentRecordingService;
    private final PaymentTransactionQueryService paymentQueryService;
    private final PaymentAllocationService paymentAllocationService;
    private final BillingReceivablesQueryApi billingReceivablesQueryApi;
    private final BillingInvoiceQueryApi billingInvoiceQueryApi;
    private final PaymentCollectionSummaryService paymentCollectionSummaryService;
    private final PaymentRefundService paymentRefundService;
    private final FinancialLedgerService financialLedgerService;
    private final PaymentStatementReconciliationService paymentStatementReconciliationService;

    public PaymentController(
            ManualPaymentRecordingService manualPaymentRecordingService,
            PaymentTransactionQueryService paymentQueryService,
            PaymentAllocationService paymentAllocationService,
            BillingReceivablesQueryApi billingReceivablesQueryApi,
            BillingInvoiceQueryApi billingInvoiceQueryApi,
            PaymentCollectionSummaryService paymentCollectionSummaryService,
            PaymentRefundService paymentRefundService,
            FinancialLedgerService financialLedgerService,
            PaymentStatementReconciliationService paymentStatementReconciliationService) {
        this.manualPaymentRecordingService = manualPaymentRecordingService;
        this.paymentQueryService = paymentQueryService;
        this.paymentAllocationService = paymentAllocationService;
        this.billingReceivablesQueryApi = billingReceivablesQueryApi;
        this.billingInvoiceQueryApi = billingInvoiceQueryApi;
        this.paymentCollectionSummaryService = paymentCollectionSummaryService;
        this.paymentRefundService = paymentRefundService;
        this.financialLedgerService = financialLedgerService;
        this.paymentStatementReconciliationService = paymentStatementReconciliationService;
    }

    @GetMapping
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.read')")
    PagedPaymentsResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID customerId) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<PaymentTransactionQueryService.PaymentSummary> result =
                paymentQueryService.list(customerId, PageRequest.of(page, safeSize));
        return PagedPaymentsResponse.from(result);
    }

    @GetMapping("/receivables/aging")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.read')")
    ReceivablesAgingResponse receivablesAging(
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) UUID organizationUnitId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate) {
        UUID tenantId = TenantContext.requireTenantId();
        BillingReceivablesQueryApi.OrganizationReceivablesScope scope =
                billingReceivablesQueryApi.resolveOrganizationReceivablesScope(organizationUnitId);
        BillingReceivablesQueryApi.ReceivablesAgingReport report =
                billingReceivablesQueryApi.summarizeAgingForOrganizationUnit(
                        tenantId, organizationUnitId, customerId, asOfDate);
        return ReceivablesAgingResponse.from(report, scope.organizationUnitId());
    }

    @GetMapping("/receivables/aging/organization-breakdown")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.read')")
    OrganizationAgingBreakdownResponse receivablesOrganizationBreakdown(
            @RequestParam UUID parentOrganizationUnitId,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate) {
        UUID tenantId = TenantContext.requireTenantId();
        BillingReceivablesQueryApi.OrganizationAgingBreakdown breakdown =
                billingReceivablesQueryApi.organizationAgingBreakdown(
                        tenantId, parentOrganizationUnitId, customerId, asOfDate);
        return OrganizationAgingBreakdownResponse.from(breakdown);
    }

    @GetMapping("/ledger")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.read')")
    PagedLedgerEntriesResponse ledger(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<FinancialLedgerEntryEntity> result =
                financialLedgerService.list(customerId, fromDate, toDate, PageRequest.of(page, safeSize));
        return PagedLedgerEntriesResponse.from(result);
    }

    @GetMapping(value = "/ledger/export", produces = "text/csv")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.read')")
    ResponseEntity<String> exportLedger(
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        String csv = financialLedgerService.exportCsv(customerId, fromDate, toDate);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"financial-ledger.csv\"")
                .body(csv);
    }

    @GetMapping("/ledger/reconciliation")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.read')")
    LedgerReconciliationResponse ledgerReconciliation(
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate) {
        FinancialLedgerService.ReconciliationReport report =
                financialLedgerService.reconcile(customerId, asOfDate);
        return LedgerReconciliationResponse.from(report);
    }

    @GetMapping("/collections/summary")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.read')")
    CollectionSummaryResponse collectionsSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false) UUID organizationUnitId) {
        BillingReceivablesQueryApi.OrganizationReceivablesScope scope =
                billingReceivablesQueryApi.resolveOrganizationReceivablesScope(organizationUnitId);
        PaymentCollectionSummaryService.CollectionSummary summary = paymentCollectionSummaryService.summarize(
                fromDate, toDate, customerId, scope.tenantWide() ? null : scope.customerIds());
        return CollectionSummaryResponse.from(summary);
    }

    @PostMapping("/manual")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.record')")
    PaymentDetailResponse recordManual(@Valid @RequestBody RecordManualPaymentRequest request) {
        var recorded = manualPaymentRecordingService.recordManualPayment(new ManualPaymentRecordingService.RecordManualPaymentCommand(
                request.customerId(),
                request.amount(),
                request.currencyCode(),
                request.providerReference(),
                request.idempotencyKey(),
                request.receivedAt(),
                (request.allocations() != null ? request.allocations() : List.<AllocationRequest>of())
                        .stream()
                        .map(row -> new ManualPaymentRecordingService.AllocationCommand(
                                row.invoiceId(), row.allocatedAmount()))
                        .toList()));
        return toDetailResponse(recorded.payment().getId(), recorded);
    }

    @GetMapping("/{paymentId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.read')")
    PaymentDetailResponse get(@PathVariable UUID paymentId) {
        return toDetailResponse(paymentId, manualPaymentRecordingService.get(paymentId));
    }

    @PostMapping("/{paymentId}/allocations")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.record')")
    PaymentDetailResponse allocate(
            @PathVariable UUID paymentId, @Valid @RequestBody AdditionalAllocationRequest request) {
        return toDetailResponse(
                paymentId,
                paymentAllocationService.allocateUnapplied(
                        paymentId, request.invoiceId(), request.allocatedAmount()));
    }

    @PostMapping("/{paymentId}/refunds")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.refund')")
    PaymentDetailResponse refund(
            @PathVariable UUID paymentId, @Valid @RequestBody RefundPaymentRequest request) {
        return toDetailResponse(
                paymentId,
                paymentRefundService.refund(
                        paymentId,
                        new PaymentRefundService.RefundCommand(
                                request.amount(),
                                request.reason(),
                                request.idempotencyKey(),
                                (request.allocations() != null
                                                ? request.allocations()
                                                : List.<RefundAllocationRequest>of())
                                        .stream()
                                        .map(row -> new PaymentRefundService.RefundAllocationCommand(
                                                row.invoiceId(), row.reversedAmount()))
                                        .toList())));
    }

    @PostMapping("/{paymentId}/refunds/{refundId}/approve")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.refund.approve')")
    PaymentDetailResponse approveRefund(@PathVariable UUID paymentId, @PathVariable UUID refundId) {
        return toDetailResponse(paymentId, paymentRefundService.approve(paymentId, refundId));
    }

    @PostMapping("/{paymentId}/reconcile")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.reconcile')")
    PaymentReconciliationRecordResponse reconcilePayment(
            @PathVariable UUID paymentId, @Valid @RequestBody ReconcilePaymentRequest request) {
        return PaymentReconciliationRecordResponse.from(paymentStatementReconciliationService.reconcilePayment(
                paymentId,
                new PaymentStatementReconciliationService.ReconcilePaymentCommand(
                        request.reconciliationReference(), request.notes())));
    }

    @PostMapping("/{paymentId}/refunds/{refundId}/reject")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.refund.approve')")
    PaymentRefundResponse rejectRefund(
            @PathVariable UUID paymentId,
            @PathVariable UUID refundId,
            @Valid @RequestBody RejectRefundRequest request) {
        return labeledRefund(paymentRefundService.reject(paymentId, refundId, request.reason()));
    }

    private PaymentDetailResponse toDetailResponse(
            UUID paymentId, ManualPaymentRecordingService.RecordedPayment recorded) {
        List<PaymentRefundService.PaymentRefundView> refunds = paymentRefundService.listForPayment(paymentId);
        return labeledPayment(recorded, refunds);
    }

    public record RecordManualPaymentRequest(
            @NotNull UUID customerId,
            @NotNull BigDecimal amount,
            String currencyCode,
            @NotBlank @Size(max = 200) String providerReference,
            @Size(max = 200) String idempotencyKey,
            Instant receivedAt,
            List<AllocationRequest> allocations) {}

    public record AdditionalAllocationRequest(@NotNull UUID invoiceId, @NotNull BigDecimal allocatedAmount) {}

    public record AllocationRequest(@NotNull UUID invoiceId, @NotNull BigDecimal allocatedAmount) {}

    public record RefundPaymentRequest(
            @NotNull BigDecimal amount,
            @NotBlank @Size(max = 500) String reason,
            @Size(max = 200) String idempotencyKey,
            List<@Valid RefundAllocationRequest> allocations) {}

    public record RefundAllocationRequest(@NotNull UUID invoiceId, @NotNull BigDecimal reversedAmount) {}

    public record RejectRefundRequest(@NotBlank @Size(max = 500) String reason) {}

    public record ReconcilePaymentRequest(
            @NotBlank @Size(max = 200) String reconciliationReference, String notes) {}

    public record PaymentReconciliationRecordResponse(
            UUID id,
            UUID paymentTransactionId,
            String reconciliationReference,
            String status,
            String notes,
            UUID reconciledByUserId,
            Instant reconciledAt) {

        static PaymentReconciliationRecordResponse from(
                PaymentStatementReconciliationService.PaymentReconciliationView view) {
            return new PaymentReconciliationRecordResponse(
                    view.id(),
                    view.paymentTransactionId(),
                    view.reconciliationReference(),
                    view.status(),
                    view.notes(),
                    view.reconciledByUserId(),
                    view.reconciledAt());
        }
    }

    public record PaymentDetailResponse(
            UUID id,
            UUID customerId,
            String provider,
            String providerReference,
            BigDecimal amount,
            String currencyCode,
            String status,
            Instant receivedAt,
            Instant verifiedAt,
            BigDecimal allocatedAmount,
            BigDecimal unappliedAmount,
            BigDecimal refundedAmount,
            UUID recordedByUserId,
            Instant createdAt,
            List<PaymentAllocationResponse> allocations,
            List<PaymentRefundResponse> refunds) {

        static PaymentDetailResponse from(
                ManualPaymentRecordingService.RecordedPayment recorded,
                List<PaymentRefundService.PaymentRefundView> refunds) {
            return from(recorded, refunds, Map.of());
        }

        static PaymentDetailResponse from(
                ManualPaymentRecordingService.RecordedPayment recorded,
                List<PaymentRefundService.PaymentRefundView> refunds,
                Map<UUID, String> invoiceNumbers) {
            PaymentTransactionEntity payment = recorded.payment();
            return new PaymentDetailResponse(
                    payment.getId(),
                    payment.getCustomerId(),
                    payment.getProvider(),
                    payment.getProviderReference(),
                    payment.getAmount(),
                    payment.getCurrencyCode(),
                    payment.getStatus(),
                    payment.getReceivedAt(),
                    payment.getVerifiedAt(),
                    recorded.allocatedAmount(),
                    recorded.unappliedAmount(),
                    recorded.refundedAmount(),
                    payment.getRecordedByUserId(),
                    payment.getCreatedAt(),
                    recorded.allocations().stream()
                            .map(entity -> PaymentAllocationResponse.from(entity, invoiceNumbers.get(entity.getInvoiceId())))
                            .toList(),
                    refunds.stream().map(view -> PaymentRefundResponse.from(view, invoiceNumbers)).toList());
        }
    }

    public record PaymentRefundResponse(
            UUID id,
            BigDecimal amount,
            String reason,
            String status,
            UUID requestedByUserId,
            Instant requestedAt,
            UUID approvedByUserId,
            Instant approvedAt,
            UUID rejectedByUserId,
            Instant rejectedAt,
            String rejectionReason,
            List<RefundAllocationResponse> allocations) {

        static PaymentRefundResponse from(
                PaymentRefundService.PaymentRefundView view, Map<UUID, String> invoiceNumbers) {
            return new PaymentRefundResponse(
                    view.id(),
                    view.amount(),
                    view.reason(),
                    view.status(),
                    view.requestedByUserId(),
                    view.requestedAt(),
                    view.approvedByUserId(),
                    view.approvedAt(),
                    view.rejectedByUserId(),
                    view.rejectedAt(),
                    view.rejectionReason(),
                    view.allocations().stream()
                            .map(row -> new RefundAllocationResponse(
                                    row.invoiceId(), row.reversedAmount(), invoiceNumbers.get(row.invoiceId())))
                            .toList());
        }
    }

    public record RefundAllocationResponse(UUID invoiceId, BigDecimal reversedAmount, String invoiceNumber) {}

    public record PagedPaymentsResponse(
            List<PaymentSummaryResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {

        static PagedPaymentsResponse from(Page<PaymentTransactionQueryService.PaymentSummary> page) {
            return new PagedPaymentsResponse(
                    page.getContent().stream().map(PaymentSummaryResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    public record PaymentSummaryResponse(
            UUID id,
            UUID customerId,
            String provider,
            String providerReference,
            BigDecimal amount,
            String currencyCode,
            String status,
            Instant receivedAt,
            Instant createdAt,
            BigDecimal allocatedAmount,
            BigDecimal unappliedAmount,
            BigDecimal refundedAmount) {

        static PaymentSummaryResponse from(PaymentTransactionQueryService.PaymentSummary summary) {
            PaymentTransactionEntity entity = summary.payment();
            return new PaymentSummaryResponse(
                    entity.getId(),
                    entity.getCustomerId(),
                    entity.getProvider(),
                    entity.getProviderReference(),
                    entity.getAmount(),
                    entity.getCurrencyCode(),
                    entity.getStatus(),
                    entity.getReceivedAt(),
                    entity.getCreatedAt(),
                    summary.allocatedAmount(),
                    summary.unappliedAmount(),
                    summary.refundedAmount());
        }
    }

    public record PaymentAllocationResponse(
            UUID id, UUID invoiceId, BigDecimal allocatedAmount, Instant createdAt, String invoiceNumber) {

        static PaymentAllocationResponse from(PaymentAllocationEntity entity, String invoiceNumber) {
            return new PaymentAllocationResponse(
                    entity.getId(),
                    entity.getInvoiceId(),
                    entity.getAllocatedAmount(),
                    entity.getCreatedAt(),
                    invoiceNumber);
        }
    }

    private PaymentDetailResponse labeledPayment(
            ManualPaymentRecordingService.RecordedPayment recorded,
            List<PaymentRefundService.PaymentRefundView> refunds) {
        List<UUID> invoiceIds = new ArrayList<>();
        recorded.allocations().forEach(allocation -> invoiceIds.add(allocation.getInvoiceId()));
        refunds.forEach(refund -> refund.allocations().forEach(row -> invoiceIds.add(row.invoiceId())));
        Map<UUID, String> invoiceNumbers =
                billingInvoiceQueryApi.invoiceNumbers(TenantContext.requireTenantId(), invoiceIds);
        return PaymentDetailResponse.from(recorded, refunds, invoiceNumbers);
    }

    private PaymentRefundResponse labeledRefund(PaymentRefundService.PaymentRefundView view) {
        Map<UUID, String> invoiceNumbers = billingInvoiceQueryApi.invoiceNumbers(
                TenantContext.requireTenantId(),
                view.allocations().stream().map(PaymentRefundService.RefundAllocationView::invoiceId).toList());
        return PaymentRefundResponse.from(view, invoiceNumbers);
    }

    public record ReceivablesAgingResponse(
            LocalDate asOfDate,
            String currencyCode,
            int openInvoiceCount,
            BigDecimal totalOutstanding,
            AgingBucketsResponse buckets,
            UUID organizationUnitId) {

        static ReceivablesAgingResponse from(
                BillingReceivablesQueryApi.ReceivablesAgingReport report, UUID organizationUnitId) {
            return new ReceivablesAgingResponse(
                    report.asOfDate(),
                    report.currencyCode(),
                    report.openInvoiceCount(),
                    report.totalOutstanding(),
                    AgingBucketsResponse.from(report.buckets()),
                    organizationUnitId);
        }
    }

    public record OrganizationAgingBreakdownResponse(
            UUID parentOrganizationUnitId, List<OrganizationAgingRowResponse> rows) {

        static OrganizationAgingBreakdownResponse from(
                BillingReceivablesQueryApi.OrganizationAgingBreakdown breakdown) {
            return new OrganizationAgingBreakdownResponse(
                    breakdown.parentOrganizationUnitId(),
                    breakdown.rows().stream()
                            .map(OrganizationAgingRowResponse::from)
                            .toList());
        }
    }

    public record OrganizationAgingRowResponse(UUID organizationUnitId, ReceivablesAgingResponse aging) {

        static OrganizationAgingRowResponse from(BillingReceivablesQueryApi.OrganizationAgingRow row) {
            return new OrganizationAgingRowResponse(
                    row.organizationUnitId(),
                    ReceivablesAgingResponse.from(row.aging(), row.organizationUnitId()));
        }
    }

    public record LedgerEntryResponse(
            UUID id,
            UUID customerId,
            String entryType,
            BigDecimal signedAmount,
            String currencyCode,
            String sourceModule,
            UUID sourceEntityId,
            String referenceCode,
            Instant effectiveAt,
            Instant createdAt) {

        static LedgerEntryResponse from(FinancialLedgerEntryEntity entity) {
            return new LedgerEntryResponse(
                    entity.getId(),
                    entity.getCustomerId(),
                    entity.getEntryType(),
                    entity.getSignedAmount(),
                    entity.getCurrencyCode(),
                    entity.getSourceModule(),
                    entity.getSourceEntityId(),
                    entity.getReferenceCode(),
                    entity.getEffectiveAt(),
                    entity.getCreatedAt());
        }
    }

    public record PagedLedgerEntriesResponse(
            List<LedgerEntryResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {

        static PagedLedgerEntriesResponse from(Page<FinancialLedgerEntryEntity> page) {
            return new PagedLedgerEntriesResponse(
                    page.getContent().stream().map(LedgerEntryResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    public record LedgerReconciliationResponse(
            LocalDate asOfDate,
            String currencyCode,
            BigDecimal ledgerNetReceivable,
            BigDecimal agingOutstanding,
            BigDecimal difference) {

        static LedgerReconciliationResponse from(FinancialLedgerService.ReconciliationReport report) {
            return new LedgerReconciliationResponse(
                    report.asOfDate(),
                    report.currencyCode(),
                    report.ledgerNetReceivable(),
                    report.agingOutstanding(),
                    report.difference());
        }
    }

    public record CollectionSummaryResponse(
            LocalDate fromDate,
            LocalDate toDate,
            String currencyCode,
            long paymentCount,
            BigDecimal totalCollected) {

        static CollectionSummaryResponse from(PaymentCollectionSummaryService.CollectionSummary summary) {
            return new CollectionSummaryResponse(
                    summary.fromDate(),
                    summary.toDate(),
                    summary.currencyCode(),
                    summary.paymentCount(),
                    summary.totalCollected());
        }
    }

    public record AgingBucketsResponse(
            BigDecimal current,
            BigDecimal days1To30,
            BigDecimal days31To60,
            BigDecimal days61To90,
            BigDecimal daysOver90) {

        static AgingBucketsResponse from(BillingReceivablesQueryApi.AgingBucketTotals buckets) {
            return new AgingBucketsResponse(
                    buckets.current(),
                    buckets.days1To30(),
                    buckets.days31To60(),
                    buckets.days61To90(),
                    buckets.daysOver90());
        }
    }
}
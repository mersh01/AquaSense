package com.aquasense.payment.api;

import com.aquasense.payment.application.ManualPaymentRecordingService;
import com.aquasense.payment.application.PaymentAllocationService;
import com.aquasense.payment.application.PaymentTransactionQueryService;
import com.aquasense.payment.infrastructure.PaymentAllocationEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private static final int MAX_PAGE_SIZE = 100;

    private final ManualPaymentRecordingService manualPaymentRecordingService;
    private final PaymentTransactionQueryService paymentQueryService;
    private final PaymentAllocationService paymentAllocationService;

    public PaymentController(
            ManualPaymentRecordingService manualPaymentRecordingService,
            PaymentTransactionQueryService paymentQueryService,
            PaymentAllocationService paymentAllocationService) {
        this.manualPaymentRecordingService = manualPaymentRecordingService;
        this.paymentQueryService = paymentQueryService;
        this.paymentAllocationService = paymentAllocationService;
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
        return PaymentDetailResponse.from(recorded);
    }

    @GetMapping("/{paymentId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.read')")
    PaymentDetailResponse get(@PathVariable UUID paymentId) {
        return PaymentDetailResponse.from(manualPaymentRecordingService.get(paymentId));
    }

    @PostMapping("/{paymentId}/allocations")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.record')")
    PaymentDetailResponse allocate(
            @PathVariable UUID paymentId, @Valid @RequestBody AdditionalAllocationRequest request) {
        return PaymentDetailResponse.from(paymentAllocationService.allocateUnapplied(
                paymentId, request.invoiceId(), request.allocatedAmount()));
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
            UUID recordedByUserId,
            Instant createdAt,
            List<PaymentAllocationResponse> allocations) {

        static PaymentDetailResponse from(ManualPaymentRecordingService.RecordedPayment recorded) {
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
                    payment.getRecordedByUserId(),
                    payment.getCreatedAt(),
                    recorded.allocations().stream().map(PaymentAllocationResponse::from).toList());
        }
    }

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
            BigDecimal unappliedAmount) {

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
                    summary.unappliedAmount());
        }
    }

    public record PaymentAllocationResponse(UUID id, UUID invoiceId, BigDecimal allocatedAmount, Instant createdAt) {

        static PaymentAllocationResponse from(PaymentAllocationEntity entity) {
            return new PaymentAllocationResponse(
                    entity.getId(),
                    entity.getInvoiceId(),
                    entity.getAllocatedAmount(),
                    entity.getCreatedAt());
        }
    }
}
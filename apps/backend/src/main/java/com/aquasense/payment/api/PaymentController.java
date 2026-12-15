package com.aquasense.payment.api;

import com.aquasense.payment.application.ManualPaymentRecordingService;
import com.aquasense.payment.infrastructure.PaymentAllocationEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final ManualPaymentRecordingService manualPaymentRecordingService;

    public PaymentController(ManualPaymentRecordingService manualPaymentRecordingService) {
        this.manualPaymentRecordingService = manualPaymentRecordingService;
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
                request.allocations().stream()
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

    public record RecordManualPaymentRequest(
            @NotNull UUID customerId,
            @NotNull BigDecimal amount,
            String currencyCode,
            @NotBlank @Size(max = 200) String providerReference,
            @Size(max = 200) String idempotencyKey,
            Instant receivedAt,
            @NotEmpty List<AllocationRequest> allocations) {}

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
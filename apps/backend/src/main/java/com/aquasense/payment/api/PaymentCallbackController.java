package com.aquasense.payment.api;

import com.aquasense.payment.application.ManualPaymentRecordingService;
import com.aquasense.payment.application.SandboxPaymentCallbackService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments/callbacks")
public class PaymentCallbackController {

    private final SandboxPaymentCallbackService sandboxPaymentCallbackService;

    public PaymentCallbackController(SandboxPaymentCallbackService sandboxPaymentCallbackService) {
        this.sandboxPaymentCallbackService = sandboxPaymentCallbackService;
    }

    @PostMapping("/sandbox")
    ResponseEntity<PaymentController.PaymentDetailResponse> sandboxCallback(
            @Valid @RequestBody SandboxCallbackRequest request) {
        SandboxPaymentCallbackService.CallbackResult result = sandboxPaymentCallbackService.process(
                new SandboxPaymentCallbackService.SandboxCallbackCommand(
                        request.customerId(),
                        request.amount(),
                        request.currencyCode(),
                        request.providerReference(),
                        request.providerTransactionId(),
                        request.receivedAt(),
                        (request.allocations() != null ? request.allocations() : List.<AllocationRequest>of())
                                .stream()
                                .map(row -> new SandboxPaymentCallbackService.AllocationCommand(
                                        row.invoiceId(), row.allocatedAmount()))
                                .toList()));
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status)
                .body(PaymentController.PaymentDetailResponse.from(result.recorded(), List.of()));
    }

    public record SandboxCallbackRequest(
            @NotNull UUID customerId,
            @NotNull BigDecimal amount,
            String currencyCode,
            @NotBlank @Size(max = 200) String providerReference,
            @NotBlank @Size(max = 200) String providerTransactionId,
            Instant receivedAt,
            List<@Valid AllocationRequest> allocations) {}

    public record AllocationRequest(@NotNull UUID invoiceId, @NotNull BigDecimal allocatedAmount) {}
}
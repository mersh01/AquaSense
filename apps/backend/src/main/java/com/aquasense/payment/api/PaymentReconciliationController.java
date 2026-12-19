package com.aquasense.payment.api;

import com.aquasense.payment.application.PaymentStatementReconciliationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments/reconciliation")
public class PaymentReconciliationController {

    private final PaymentStatementReconciliationService reconciliationService;

    public PaymentReconciliationController(PaymentStatementReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @PostMapping("/statements")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.reconcile')")
    StatementBatchResponse importStatement(@Valid @RequestBody ImportStatementRequest request) {
        return StatementBatchResponse.from(reconciliationService.importStatement(
                new PaymentStatementReconciliationService.ImportStatementCommand(
                        request.provider(),
                        request.statementReference(),
                        request.periodFrom(),
                        request.periodTo(),
                        request.lines().stream()
                                .map(line -> new PaymentStatementReconciliationService.StatementLineCommand(
                                        line.providerReference(),
                                        line.amount(),
                                        line.currencyCode(),
                                        line.transactionAt()))
                                .toList())));
    }

    @PostMapping("/batches/{batchId}/match")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.reconcile')")
    StatementBatchResponse matchBatch(@PathVariable UUID batchId) {
        return StatementBatchResponse.from(reconciliationService.processMatching(batchId));
    }

    @GetMapping("/batches/{batchId}")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('payment.reconcile')")
    StatementBatchResponse getBatch(@PathVariable UUID batchId) {
        return StatementBatchResponse.from(reconciliationService.getBatch(batchId));
    }

    public record ImportStatementRequest(
            @NotBlank @Size(max = 100) String provider,
            @NotBlank @Size(max = 200) String statementReference,
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodFrom,
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate periodTo,
            @NotEmpty List<@NotNull @Valid StatementLineRequest> lines) {}

    public record StatementLineRequest(
            @NotBlank @Size(max = 200) String providerReference,
            @NotNull @Positive @Digits(integer = 18, fraction = 2) BigDecimal amount,
            @Pattern(regexp = "[A-Za-z]{3}") String currencyCode,
            @NotNull Instant transactionAt) {}

    public record StatementBatchResponse(
            UUID id,
            String provider,
            String statementReference,
            LocalDate periodFrom,
            LocalDate periodTo,
            String status,
            Instant importedAt,
            Instant matchedAt,
            int matchedCount,
            int discrepancyCount,
            int unmatchedInternalCount,
            List<StatementLineResponse> lines,
            List<UnmatchedInternalPaymentResponse> unmatchedInternalPayments) {

        static StatementBatchResponse from(PaymentStatementReconciliationService.StatementBatchView view) {
            return new StatementBatchResponse(
                    view.id(),
                    view.provider(),
                    view.statementReference(),
                    view.periodFrom(),
                    view.periodTo(),
                    view.status(),
                    view.importedAt(),
                    view.matchedAt(),
                    view.matchedCount(),
                    view.discrepancyCount(),
                    view.unmatchedInternalCount(),
                    view.lines().stream().map(StatementLineResponse::from).toList(),
                    view.unmatchedInternalPayments().stream()
                            .map(UnmatchedInternalPaymentResponse::from)
                            .toList());
        }
    }

    public record StatementLineResponse(
            UUID id,
            int lineNumber,
            String providerReference,
            BigDecimal amount,
            String currencyCode,
            Instant transactionAt,
            String matchStatus,
            String discrepancyType,
            UUID matchedPaymentId) {

        static StatementLineResponse from(PaymentStatementReconciliationService.StatementLineView view) {
            return new StatementLineResponse(
                    view.id(),
                    view.lineNumber(),
                    view.providerReference(),
                    view.amount(),
                    view.currencyCode(),
                    view.transactionAt(),
                    view.matchStatus(),
                    view.discrepancyType(),
                    view.matchedPaymentId());
        }
    }

    public record UnmatchedInternalPaymentResponse(
            UUID paymentId, String providerReference, BigDecimal amount, String currencyCode) {

        static UnmatchedInternalPaymentResponse from(
                PaymentStatementReconciliationService.UnmatchedInternalPaymentView view) {
            return new UnmatchedInternalPaymentResponse(
                    view.paymentId(), view.providerReference(), view.amount(), view.currencyCode());
        }
    }
}
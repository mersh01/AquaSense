package com.aquasense.payment.application;

import com.aquasense.billing.api.BillingInvoicePaymentApi;
import com.aquasense.payment.infrastructure.PaymentAllocationEntity;
import com.aquasense.payment.infrastructure.PaymentAllocationRepository;
import com.aquasense.payment.infrastructure.PaymentRefundAllocationEntity;
import com.aquasense.payment.infrastructure.PaymentRefundAllocationRepository;
import com.aquasense.payment.infrastructure.PaymentRefundEntity;
import com.aquasense.payment.infrastructure.PaymentRefundRepository;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentRefundService {

    public static final String STATUS_PARTIALLY_REFUNDED = "PARTIALLY_REFUNDED";
    public static final String STATUS_REFUNDED = "REFUNDED";

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final PaymentRefundRepository paymentRefundRepository;
    private final PaymentRefundAllocationRepository paymentRefundAllocationRepository;
    private final BillingInvoicePaymentApi billingInvoicePaymentApi;
    private final PaymentAccessContext paymentAccessContext;
    private final ManualPaymentRecordingService manualPaymentRecordingService;
    private final FinancialLedgerService financialLedgerService;

    public PaymentRefundService(
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            PaymentRefundRepository paymentRefundRepository,
            PaymentRefundAllocationRepository paymentRefundAllocationRepository,
            BillingInvoicePaymentApi billingInvoicePaymentApi,
            PaymentAccessContext paymentAccessContext,
            ManualPaymentRecordingService manualPaymentRecordingService,
            FinancialLedgerService financialLedgerService) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.paymentRefundRepository = paymentRefundRepository;
        this.paymentRefundAllocationRepository = paymentRefundAllocationRepository;
        this.billingInvoicePaymentApi = billingInvoicePaymentApi;
        this.paymentAccessContext = paymentAccessContext;
        this.manualPaymentRecordingService = manualPaymentRecordingService;
        this.financialLedgerService = financialLedgerService;
    }

    @Transactional
    public ManualPaymentRecordingService.RecordedPayment refund(UUID paymentId, RefundCommand command) {
        UUID tenantId = TenantContext.requireTenantId();
        if (command.idempotencyKey() != null && !command.idempotencyKey().isBlank()) {
            var existing = paymentRefundRepository.findByTenantIdAndIdempotencyKey(
                    tenantId, command.idempotencyKey().trim());
            if (existing.isPresent()) {
                return manualPaymentRecordingService.get(paymentId);
            }
        }

        PaymentTransactionEntity payment = paymentTransactionRepository
                .findByTenantIdAndId(tenantId, paymentId)
                .orElseThrow(() -> new UnknownPaymentTransactionException(paymentId));
        if (!PaymentTransactionEntity.STATUS_VERIFIED.equals(payment.getStatus())
                && !STATUS_PARTIALLY_REFUNDED.equals(payment.getStatus())) {
            throw new PaymentNotRefundableException(paymentId);
        }

        validateCommand(command);
        BigDecimal alreadyRefunded = paymentRefundRepository.sumRefundedAmount(tenantId, paymentId);
        BigDecimal refundable = payment.getAmount().subtract(alreadyRefunded);
        if (command.amount().compareTo(refundable) > 0) {
            throw new RefundExceedsAvailableException(command.amount(), refundable);
        }

        List<PaymentAllocationEntity> allocations =
                paymentAllocationRepository.findByTenantIdAndPaymentTransactionIdOrderByCreatedAtAsc(
                        tenantId, paymentId);
        Map<UUID, BigDecimal> allocatedByInvoice = new HashMap<>();
        for (PaymentAllocationEntity allocation : allocations) {
            allocatedByInvoice.put(allocation.getInvoiceId(), allocation.getAllocatedAmount());
        }

        BigDecimal reversalTotal = BigDecimal.ZERO;
        for (RefundAllocationCommand reversal : command.allocations()) {
            BigDecimal allocated = allocatedByInvoice.get(reversal.invoiceId());
            if (allocated == null) {
                throw InvalidPaymentRefundAllocationException.invoiceNotAllocated(reversal.invoiceId());
            }
            BigDecimal alreadyReversed = paymentRefundAllocationRepository.sumReversedForPaymentInvoice(
                    tenantId, paymentId, reversal.invoiceId());
            BigDecimal remaining = allocated.subtract(alreadyReversed);
            if (reversal.reversedAmount().compareTo(remaining) > 0) {
                throw InvalidPaymentRefundAllocationException.reversalExceedsAllocation(reversal.invoiceId());
            }
            BillingInvoicePaymentApi.InvoicePaymentView invoice =
                    billingInvoicePaymentApi.requireAllocatableInvoice(tenantId, reversal.invoiceId());
            if (!payment.getCustomerId().equals(invoice.customerId())) {
                throw InvalidPaymentRefundAllocationException.invoiceNotAllocated(reversal.invoiceId());
            }
            reversalTotal = reversalTotal.add(reversal.reversedAmount());
        }
        if (reversalTotal.compareTo(command.amount()) > 0) {
            throw new IllegalArgumentException("Sum of allocation reversals exceeds refund amount");
        }

        BigDecimal grossAllocated = allocations.stream()
                .map(PaymentAllocationEntity::getAllocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal unappliedBefore = payment.getAmount().subtract(grossAllocated).subtract(alreadyRefunded);
        BigDecimal unappliedRefund = command.amount().subtract(reversalTotal);
        if (unappliedRefund.compareTo(unappliedBefore) > 0) {
            throw new RefundExceedsAvailableException(command.amount(), refundable);
        }

        PaymentRefundEntity refund = new PaymentRefundEntity();
        refund.setTenantId(tenantId);
        refund.setPaymentTransactionId(paymentId);
        refund.setAmount(command.amount());
        refund.setReason(command.reason().trim());
        if (command.idempotencyKey() != null && !command.idempotencyKey().isBlank()) {
            refund.setIdempotencyKey(command.idempotencyKey().trim());
        }
        refund.setRefundedByUserId(paymentAccessContext.requireUserId(tenantId));
        refund.setRefundedAt(Instant.now());

        try {
            paymentRefundRepository.save(refund);
        } catch (DataIntegrityViolationException ex) {
            if (command.idempotencyKey() != null && !command.idempotencyKey().isBlank()) {
                return manualPaymentRecordingService.get(paymentId);
            }
            throw ex;
        }

        for (RefundAllocationCommand reversal : command.allocations()) {
            billingInvoicePaymentApi.reversePaymentAllocation(
                    tenantId, reversal.invoiceId(), reversal.reversedAmount());
            PaymentRefundAllocationEntity row = new PaymentRefundAllocationEntity();
            row.setTenantId(tenantId);
            row.setPaymentRefundId(refund.getId());
            row.setInvoiceId(reversal.invoiceId());
            row.setReversedAmount(reversal.reversedAmount());
            paymentRefundAllocationRepository.save(row);
        }

        BigDecimal totalRefunded = alreadyRefunded.add(command.amount());
        if (totalRefunded.compareTo(payment.getAmount()) == 0) {
            payment.setStatus(STATUS_REFUNDED);
        } else {
            payment.setStatus(STATUS_PARTIALLY_REFUNDED);
        }

        String ledgerReference = "REFUND:" + refund.getId();
        financialLedgerService.recordPaymentRefund(
                tenantId,
                payment.getCustomerId(),
                refund.getId(),
                ledgerReference,
                refund.getAmount(),
                payment.getCurrencyCode(),
                refund.getRefundedAt());

        return manualPaymentRecordingService.get(paymentId);
    }

    private static void validateCommand(RefundCommand command) {
        if (command.amount() == null || command.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (command.reason() == null || command.reason().isBlank()) {
            throw new IllegalArgumentException("reason is required");
        }
        if (command.reason().trim().length() > 500) {
            throw new IllegalArgumentException("reason must be at most 500 characters");
        }
        if (command.allocations() == null) {
            throw new IllegalArgumentException("allocations is required");
        }
        for (RefundAllocationCommand row : command.allocations()) {
            if (row.invoiceId() == null) {
                throw new IllegalArgumentException("invoiceId is required on each allocation reversal");
            }
            if (row.reversedAmount() == null || row.reversedAmount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("reversedAmount must be positive");
            }
        }
    }

    public record RefundAllocationCommand(UUID invoiceId, BigDecimal reversedAmount) {}

    public record RefundCommand(
            BigDecimal amount, String reason, String idempotencyKey, List<RefundAllocationCommand> allocations) {}
}
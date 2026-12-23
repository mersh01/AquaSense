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
    private final PaymentRefundPolicyService paymentRefundPolicyService;

    public PaymentRefundService(
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            PaymentRefundRepository paymentRefundRepository,
            PaymentRefundAllocationRepository paymentRefundAllocationRepository,
            BillingInvoicePaymentApi billingInvoicePaymentApi,
            PaymentAccessContext paymentAccessContext,
            ManualPaymentRecordingService manualPaymentRecordingService,
            FinancialLedgerService financialLedgerService,
            PaymentRefundPolicyService paymentRefundPolicyService) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.paymentRefundRepository = paymentRefundRepository;
        this.paymentRefundAllocationRepository = paymentRefundAllocationRepository;
        this.billingInvoicePaymentApi = billingInvoicePaymentApi;
        this.paymentAccessContext = paymentAccessContext;
        this.manualPaymentRecordingService = manualPaymentRecordingService;
        this.financialLedgerService = financialLedgerService;
        this.paymentRefundPolicyService = paymentRefundPolicyService;
    }

    @Transactional(readOnly = true)
    public List<PaymentRefundView> listForPayment(UUID paymentId) {
        UUID tenantId = TenantContext.requireTenantId();
        paymentTransactionRepository
                .findByTenantIdAndId(tenantId, paymentId)
                .orElseThrow(() -> new UnknownPaymentTransactionException(paymentId));
        return paymentRefundRepository
                .findByTenantIdAndPaymentTransactionIdOrderByRefundedAtAsc(tenantId, paymentId)
                .stream()
                .map(refund -> toView(tenantId, refund))
                .toList();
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
                .findByTenantIdAndIdForUpdate(tenantId, paymentId)
                .orElseThrow(() -> new UnknownPaymentTransactionException(paymentId));
        if (!PaymentTransactionEntity.STATUS_VERIFIED.equals(payment.getStatus())
                && !STATUS_PARTIALLY_REFUNDED.equals(payment.getStatus())) {
            throw new PaymentNotRefundableException(paymentId);
        }

        validateCommand(command);
        RefundReservation reservation = computeReservation(tenantId, paymentId, payment);
        if (command.amount().compareTo(reservation.refundable()) > 0) {
            throw new RefundExceedsAvailableException(command.amount(), reservation.refundable());
        }

        validateAllocationReversals(tenantId, paymentId, payment, command, reservation);

        boolean requiresApproval = paymentRefundPolicyService.requiresApproval(tenantId);
        UUID requesterId = paymentAccessContext.requireUserId(tenantId);
        Instant now = Instant.now();

        PaymentRefundEntity refund = new PaymentRefundEntity();
        refund.setTenantId(tenantId);
        refund.setPaymentTransactionId(paymentId);
        refund.setAmount(command.amount());
        refund.setReason(command.reason().trim());
        if (command.idempotencyKey() != null && !command.idempotencyKey().isBlank()) {
            refund.setIdempotencyKey(command.idempotencyKey().trim());
        }
        refund.setRefundedByUserId(requesterId);
        refund.setRefundedAt(now);

        if (requiresApproval) {
            refund.setStatus(PaymentRefundEntity.STATUS_PENDING);
        } else {
            refund.setStatus(PaymentRefundEntity.STATUS_COMPLETED);
            refund.setApprovedByUserId(requesterId);
            refund.setApprovedAt(now);
        }

        try {
            paymentRefundRepository.save(refund);
        } catch (DataIntegrityViolationException ex) {
            if (command.idempotencyKey() != null && !command.idempotencyKey().isBlank()) {
                return manualPaymentRecordingService.get(paymentId);
            }
            throw ex;
        }

        saveAllocationRows(tenantId, refund.getId(), command.allocations());

        if (requiresApproval) {
            return manualPaymentRecordingService.get(paymentId);
        }

        applyCompletedRefund(tenantId, payment, refund);
        return manualPaymentRecordingService.get(paymentId);
    }

    @Transactional
    public ManualPaymentRecordingService.RecordedPayment approve(UUID paymentId, UUID refundId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID approverId = paymentAccessContext.requireUserId(tenantId);

        PaymentTransactionEntity payment = paymentTransactionRepository
                .findByTenantIdAndIdForUpdate(tenantId, paymentId)
                .orElseThrow(() -> new UnknownPaymentTransactionException(paymentId));

        PaymentRefundEntity refund = paymentRefundRepository
                .findByTenantIdAndId(tenantId, refundId)
                .orElseThrow(() -> new UnknownPaymentRefundException(refundId));
        if (!refund.getPaymentTransactionId().equals(paymentId)) {
            throw new UnknownPaymentRefundException(refundId);
        }
        if (!PaymentRefundEntity.STATUS_PENDING.equals(refund.getStatus())) {
            throw new PaymentRefundNotPendingException(refundId);
        }
        if (approverId.equals(refund.getRefundedByUserId())) {
            throw new PaymentRefundSelfApprovalException();
        }

        Instant now = Instant.now();
        refund.setStatus(PaymentRefundEntity.STATUS_COMPLETED);
        refund.setApprovedByUserId(approverId);
        refund.setApprovedAt(now);
        refund.setRefundedAt(now);

        applyCompletedRefund(tenantId, payment, refund);
        return manualPaymentRecordingService.get(paymentId);
    }

    @Transactional
    public PaymentRefundView reject(UUID paymentId, UUID refundId, String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        paymentTransactionRepository
                .findByTenantIdAndIdForUpdate(tenantId, paymentId)
                .orElseThrow(() -> new UnknownPaymentTransactionException(paymentId));

        PaymentRefundEntity refund = paymentRefundRepository
                .findByTenantIdAndId(tenantId, refundId)
                .orElseThrow(() -> new UnknownPaymentRefundException(refundId));
        if (!refund.getPaymentTransactionId().equals(paymentId)) {
            throw new UnknownPaymentRefundException(refundId);
        }
        if (!PaymentRefundEntity.STATUS_PENDING.equals(refund.getStatus())) {
            throw new PaymentRefundNotPendingException(refundId);
        }

        String trimmedReason = reason != null ? reason.trim() : "";
        if (trimmedReason.isEmpty()) {
            throw new IllegalArgumentException("reason is required");
        }
        if (trimmedReason.length() > 500) {
            throw new IllegalArgumentException("reason must be at most 500 characters");
        }

        refund.setStatus(PaymentRefundEntity.STATUS_REJECTED);
        refund.setRejectedByUserId(paymentAccessContext.requireUserId(tenantId));
        refund.setRejectedAt(Instant.now());
        refund.setRejectionReason(trimmedReason);
        return toView(tenantId, refund);
    }

    private void applyCompletedRefund(UUID tenantId, PaymentTransactionEntity payment, PaymentRefundEntity refund) {
        paymentTransactionRepository
                .findByTenantIdAndIdForUpdate(tenantId, payment.getId())
                .orElseThrow(() -> new UnknownPaymentTransactionException(payment.getId()));

        List<PaymentRefundAllocationEntity> allocationRows =
                paymentRefundAllocationRepository.findByTenantIdAndPaymentRefundIdOrderByCreatedAtAsc(
                        tenantId, refund.getId());

        allocationRows.sort((left, right) -> left.getInvoiceId().compareTo(right.getInvoiceId()));
        for (PaymentRefundAllocationEntity row : allocationRows) {
            billingInvoicePaymentApi.reversePaymentAllocation(
                    tenantId, row.getInvoiceId(), row.getReversedAmount());
        }

        BigDecimal totalRefunded =
                paymentRefundRepository.sumCompletedRefundedAmount(tenantId, payment.getId());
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
                refund.getApprovedAt() != null ? refund.getApprovedAt() : refund.getRefundedAt());
    }

    private void saveAllocationRows(UUID tenantId, UUID refundId, List<RefundAllocationCommand> allocations) {
        for (RefundAllocationCommand reversal : allocations) {
            PaymentRefundAllocationEntity row = new PaymentRefundAllocationEntity();
            row.setTenantId(tenantId);
            row.setPaymentRefundId(refundId);
            row.setInvoiceId(reversal.invoiceId());
            row.setReversedAmount(reversal.reversedAmount());
            paymentRefundAllocationRepository.save(row);
        }
    }

    private RefundReservation computeReservation(
            UUID tenantId, UUID paymentId, PaymentTransactionEntity payment) {
        BigDecimal completedRefunded = paymentRefundRepository.sumCompletedRefundedAmount(tenantId, paymentId);
        BigDecimal pendingRefunded = paymentRefundRepository.sumPendingRefundAmount(tenantId, paymentId);
        BigDecimal reserved = completedRefunded.add(pendingRefunded);
        BigDecimal refundable = payment.getAmount().subtract(reserved);
        return new RefundReservation(refundable, completedRefunded, pendingRefunded);
    }

    private void validateAllocationReversals(
            UUID tenantId,
            UUID paymentId,
            PaymentTransactionEntity payment,
            RefundCommand command,
            RefundReservation reservation) {
        List<PaymentAllocationEntity> allocations =
                paymentAllocationRepository.findByTenantIdAndPaymentTransactionIdOrderByCreatedAtAsc(
                        tenantId, paymentId);
        Map<UUID, BigDecimal> allocatedByInvoice = new HashMap<>();
        for (PaymentAllocationEntity allocation : allocations) {
            allocatedByInvoice.put(allocation.getInvoiceId(), allocation.getAllocatedAmount());
        }

        BigDecimal reversalTotal = BigDecimal.ZERO;
        List<RefundAllocationCommand> sortedReversals = command.allocations().stream()
                .sorted((left, right) -> left.invoiceId().compareTo(right.invoiceId()))
                .toList();
        for (RefundAllocationCommand reversal : sortedReversals) {
            BigDecimal allocated = allocatedByInvoice.get(reversal.invoiceId());
            if (allocated == null) {
                throw InvalidPaymentRefundAllocationException.invoiceNotAllocated(reversal.invoiceId());
            }
            BigDecimal completedReversed = paymentRefundAllocationRepository.sumCompletedReversedForPaymentInvoice(
                    tenantId, paymentId, reversal.invoiceId());
            BigDecimal pendingReversed = paymentRefundAllocationRepository.sumPendingReversedForPaymentInvoice(
                    tenantId, paymentId, reversal.invoiceId());
            BigDecimal remaining = allocated.subtract(completedReversed).subtract(pendingReversed);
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
        BigDecimal completedReversals =
                paymentRefundAllocationRepository.sumCompletedReversedForPayment(tenantId, paymentId);
        BigDecimal pendingReversals =
                paymentRefundAllocationRepository.sumPendingReversedForPayment(tenantId, paymentId);
        BigDecimal unappliedBefore = payment
                .getAmount()
                .subtract(grossAllocated)
                .subtract(reservation.completedRefunded().subtract(completedReversals))
                .subtract(reservation.pendingRefunded().subtract(pendingReversals));
        BigDecimal unappliedRefund = command.amount().subtract(reversalTotal);
        if (unappliedRefund.compareTo(unappliedBefore) > 0) {
            throw new RefundExceedsAvailableException(command.amount(), reservation.refundable());
        }
    }

    private PaymentRefundView toView(UUID tenantId, PaymentRefundEntity refund) {
        List<PaymentRefundAllocationEntity> allocations =
                paymentRefundAllocationRepository.findByTenantIdAndPaymentRefundIdOrderByCreatedAtAsc(
                        tenantId, refund.getId());
        List<RefundAllocationView> allocationViews = allocations.stream()
                .map(row -> new RefundAllocationView(row.getInvoiceId(), row.getReversedAmount()))
                .toList();
        return new PaymentRefundView(
                refund.getId(),
                refund.getAmount(),
                refund.getReason(),
                refund.getStatus(),
                refund.getRefundedByUserId(),
                refund.getRefundedAt(),
                refund.getApprovedByUserId(),
                refund.getApprovedAt(),
                refund.getRejectedByUserId(),
                refund.getRejectedAt(),
                refund.getRejectionReason(),
                allocationViews);
    }

    public static PaymentAmounts computePaymentAmounts(
            PaymentTransactionEntity payment,
            BigDecimal grossAllocated,
            BigDecimal completedRefunded,
            BigDecimal pendingRefunded,
            BigDecimal completedReversals,
            BigDecimal pendingReversals) {
        BigDecimal netAllocated = grossAllocated.subtract(completedReversals);
        BigDecimal unapplied = payment
                .getAmount()
                .subtract(grossAllocated)
                .subtract(completedRefunded.subtract(completedReversals))
                .subtract(pendingRefunded.subtract(pendingReversals));
        return new PaymentAmounts(netAllocated, unapplied, completedRefunded);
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

    private record RefundReservation(BigDecimal refundable, BigDecimal completedRefunded, BigDecimal pendingRefunded) {}

    public record PaymentAmounts(BigDecimal allocatedAmount, BigDecimal unappliedAmount, BigDecimal refundedAmount) {}

    public record RefundAllocationView(UUID invoiceId, BigDecimal reversedAmount) {}

    public record PaymentRefundView(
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
            List<RefundAllocationView> allocations) {}

    public record RefundAllocationCommand(UUID invoiceId, BigDecimal reversedAmount) {}

    public record RefundCommand(
            BigDecimal amount, String reason, String idempotencyKey, List<RefundAllocationCommand> allocations) {}
}
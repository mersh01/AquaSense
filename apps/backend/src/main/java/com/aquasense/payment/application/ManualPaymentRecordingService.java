package com.aquasense.payment.application;

import com.aquasense.billing.api.BillingInvoicePaymentApi;
import com.aquasense.payment.infrastructure.PaymentAllocationEntity;
import com.aquasense.payment.infrastructure.PaymentAllocationRepository;
import com.aquasense.payment.infrastructure.PaymentRefundAllocationRepository;
import com.aquasense.payment.infrastructure.PaymentRefundRepository;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class ManualPaymentRecordingService {

    public static final int MAX_REFERENCE_LENGTH = 200;
    public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 200;

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final BillingInvoicePaymentApi billingInvoicePaymentApi;
    private final TenantQueryApi tenantQueryApi;
    private final PaymentAccessContext paymentAccessContext;
    private final PaymentRefundRepository paymentRefundRepository;
    private final PaymentRefundAllocationRepository paymentRefundAllocationRepository;
    private final FinancialLedgerService financialLedgerService;

    public ManualPaymentRecordingService(
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            BillingInvoicePaymentApi billingInvoicePaymentApi,
            TenantQueryApi tenantQueryApi,
            PaymentAccessContext paymentAccessContext,
            PaymentRefundRepository paymentRefundRepository,
            PaymentRefundAllocationRepository paymentRefundAllocationRepository,
            FinancialLedgerService financialLedgerService) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.billingInvoicePaymentApi = billingInvoicePaymentApi;
        this.tenantQueryApi = tenantQueryApi;
        this.paymentAccessContext = paymentAccessContext;
        this.paymentRefundRepository = paymentRefundRepository;
        this.paymentRefundAllocationRepository = paymentRefundAllocationRepository;
        this.financialLedgerService = financialLedgerService;
    }

    @Transactional
    public RecordedPayment recordManualPayment(RecordManualPaymentCommand command) {
        UUID tenantId = TenantContext.requireTenantId();
        if (command.idempotencyKey() != null && !command.idempotencyKey().isBlank()) {
            var existing = paymentTransactionRepository.findByTenantIdAndIdempotencyKey(
                    tenantId, command.idempotencyKey().trim());
            if (existing.isPresent()) {
                return loadRecordedPayment(tenantId, existing.get());
            }
        }

        validateCommand(command);
        String currency = command.currencyCode() != null && !command.currencyCode().isBlank()
                ? command.currencyCode().trim().toUpperCase()
                : tenantQueryApi.getCurrencyCode(tenantId);
        Instant receivedAt = command.receivedAt() != null ? command.receivedAt() : Instant.now();
        Instant verifiedAt = Instant.now();

        BigDecimal allocationTotal = command.allocations().stream()
                .map(AllocationCommand::allocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (allocationTotal.compareTo(command.amount()) > 0) {
            throw InvalidPaymentAllocationException.allocationSumExceedsPayment(command.amount(), allocationTotal);
        }

        PaymentTransactionEntity payment = new PaymentTransactionEntity();
        payment.setTenantId(tenantId);
        payment.setCustomerId(command.customerId());
        payment.setProvider(resolveProvider(command.provider()));
        payment.setProviderReference(command.providerReference().trim());
        if (command.idempotencyKey() != null && !command.idempotencyKey().isBlank()) {
            payment.setIdempotencyKey(command.idempotencyKey().trim());
        }
        payment.setAmount(command.amount());
        payment.setCurrencyCode(currency);
        payment.setStatus(PaymentTransactionEntity.STATUS_VERIFIED);
        payment.setReceivedAt(receivedAt);
        payment.setVerifiedAt(verifiedAt);
        payment.setRecordedByUserId(paymentAccessContext.requireUserId(tenantId));

        try {
            paymentTransactionRepository.save(payment);
        } catch (DataIntegrityViolationException ex) {
            if (command.idempotencyKey() != null && !command.idempotencyKey().isBlank()) {
                return paymentTransactionRepository
                        .findByTenantIdAndIdempotencyKey(tenantId, command.idempotencyKey().trim())
                        .map(entity -> loadRecordedPayment(tenantId, entity))
                        .orElseThrow(() -> new DuplicatePaymentReferenceException(command.providerReference()));
            }
            throw new DuplicatePaymentReferenceException(command.providerReference());
        }

        paymentTransactionRepository.findByTenantIdAndIdForUpdate(tenantId, payment.getId());

        List<PaymentAllocationEntity> savedAllocations = new ArrayList<>();
        List<AllocationCommand> sortedAllocations = command.allocations().stream()
                .sorted(Comparator.comparing(AllocationCommand::invoiceId))
                .toList();
        for (AllocationCommand allocation : sortedAllocations) {
            try {
                billingInvoicePaymentApi.applyPaymentAllocation(
                        tenantId,
                        allocation.invoiceId(),
                        command.customerId(),
                        currency,
                        allocation.allocatedAmount());
            } catch (IllegalArgumentException ex) {
                if ("Invoice customer does not match payment customer".equals(ex.getMessage())) {
                    throw InvalidPaymentAllocationException.customerMismatch();
                }
                if ("Invoice currency does not match payment currency".equals(ex.getMessage())) {
                    throw InvalidPaymentAllocationException.currencyMismatch();
                }
                throw ex;
            }
            PaymentAllocationEntity row = new PaymentAllocationEntity();
            row.setTenantId(tenantId);
            row.setPaymentTransactionId(payment.getId());
            row.setInvoiceId(allocation.invoiceId());
            row.setAllocatedAmount(allocation.allocatedAmount());
            savedAllocations.add(paymentAllocationRepository.save(row));
        }

        financialLedgerService.recordPaymentCollection(
                tenantId,
                payment.getCustomerId(),
                payment.getId(),
                payment.getProviderReference(),
                payment.getAmount(),
                payment.getCurrencyCode(),
                payment.getReceivedAt());

        return loadRecordedPayment(tenantId, payment);
    }

    @Transactional(readOnly = true)
    public RecordedPayment get(UUID paymentId) {
        UUID tenantId = TenantContext.requireTenantId();
        PaymentTransactionEntity payment = paymentTransactionRepository
                .findByTenantIdAndId(tenantId, paymentId)
                .orElseThrow(() -> new UnknownPaymentTransactionException(paymentId));
        return loadRecordedPayment(tenantId, payment);
    }

    private RecordedPayment loadRecordedPayment(UUID tenantId, PaymentTransactionEntity payment) {
        List<PaymentAllocationEntity> allocations =
                paymentAllocationRepository.findByTenantIdAndPaymentTransactionIdOrderByCreatedAtAsc(
                        tenantId, payment.getId());
        BigDecimal grossAllocated = allocations.stream()
                .map(PaymentAllocationEntity::getAllocatedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal completedRefunded = paymentRefundRepository.sumCompletedRefundedAmount(tenantId, payment.getId());
        BigDecimal pendingRefunded = paymentRefundRepository.sumPendingRefundAmount(tenantId, payment.getId());
        BigDecimal completedReversals =
                paymentRefundAllocationRepository.sumCompletedReversedForPayment(tenantId, payment.getId());
        BigDecimal pendingReversals =
                paymentRefundAllocationRepository.sumPendingReversedForPayment(tenantId, payment.getId());
        PaymentRefundService.PaymentAmounts amounts = PaymentRefundService.computePaymentAmounts(
                payment,
                grossAllocated,
                completedRefunded,
                pendingRefunded,
                completedReversals,
                pendingReversals);
        return new RecordedPayment(
                payment, allocations, amounts.allocatedAmount(), amounts.unappliedAmount(), amounts.refundedAmount());
    }

    private static void validateCommand(RecordManualPaymentCommand command) {
        if (command.customerId() == null) {
            throw new IllegalArgumentException("customerId is required");
        }
        if (command.amount() == null || command.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (command.providerReference() == null || command.providerReference().isBlank()) {
            throw new IllegalArgumentException("providerReference is required");
        }
        if (command.providerReference().trim().length() > MAX_REFERENCE_LENGTH) {
            throw new IllegalArgumentException("providerReference must be at most " + MAX_REFERENCE_LENGTH + " characters");
        }
        if (command.idempotencyKey() != null && command.idempotencyKey().length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "idempotencyKey must be at most " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        if (command.allocations() == null) {
            throw new IllegalArgumentException("allocations is required");
        }
        for (AllocationCommand allocation : command.allocations()) {
            if (allocation.invoiceId() == null) {
                throw new IllegalArgumentException("invoiceId is required on each allocation");
            }
            if (allocation.allocatedAmount() == null
                    || allocation.allocatedAmount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("allocatedAmount must be positive");
            }
        }
    }

    public record AllocationCommand(UUID invoiceId, BigDecimal allocatedAmount) {}

    public record RecordManualPaymentCommand(
            UUID customerId,
            BigDecimal amount,
            String currencyCode,
            String providerReference,
            String idempotencyKey,
            Instant receivedAt,
            List<AllocationCommand> allocations,
            String provider) {

        public RecordManualPaymentCommand(
                UUID customerId,
                BigDecimal amount,
                String currencyCode,
                String providerReference,
                String idempotencyKey,
                Instant receivedAt,
                List<AllocationCommand> allocations) {
            this(customerId, amount, currencyCode, providerReference, idempotencyKey, receivedAt, allocations, null);
        }
    }

    private static String resolveProvider(String provider) {
        if (provider == null || provider.isBlank()) {
            return PaymentTransactionEntity.PROVIDER_MANUAL;
        }
        return provider.trim().toUpperCase();
    }

    public record RecordedPayment(
            PaymentTransactionEntity payment,
            List<PaymentAllocationEntity> allocations,
            BigDecimal allocatedAmount,
            BigDecimal unappliedAmount,
            BigDecimal refundedAmount) {}
}
package com.aquasense.payment.application;

import com.aquasense.payment.infrastructure.PaymentReconciliationEntity;
import com.aquasense.payment.infrastructure.PaymentReconciliationRepository;
import com.aquasense.payment.infrastructure.PaymentStatementBatchEntity;
import com.aquasense.payment.infrastructure.PaymentStatementBatchRepository;
import com.aquasense.payment.infrastructure.PaymentStatementLineEntity;
import com.aquasense.payment.infrastructure.PaymentStatementLineRepository;
import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class PaymentStatementReconciliationService {

    private final PaymentStatementBatchRepository batchRepository;
    private final PaymentStatementLineRepository lineRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final PaymentReconciliationRepository paymentReconciliationRepository;
    private final PaymentAccessContext paymentAccessContext;
    private final TenantQueryApi tenantQueryApi;

    public PaymentStatementReconciliationService(
            PaymentStatementBatchRepository batchRepository,
            PaymentStatementLineRepository lineRepository,
            PaymentTransactionRepository paymentTransactionRepository,
            PaymentReconciliationRepository paymentReconciliationRepository,
            PaymentAccessContext paymentAccessContext,
            TenantQueryApi tenantQueryApi) {
        this.batchRepository = batchRepository;
        this.lineRepository = lineRepository;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.paymentReconciliationRepository = paymentReconciliationRepository;
        this.paymentAccessContext = paymentAccessContext;
        this.tenantQueryApi = tenantQueryApi;
    }

    @Transactional
    public StatementBatchView importStatement(ImportStatementCommand command) {
        UUID tenantId = TenantContext.requireTenantId();
        validateImport(command);

        String provider = command.provider().trim().toUpperCase(Locale.ROOT);
        String statementReference = command.statementReference().trim();
        if (batchRepository
                .findByTenantIdAndProviderAndStatementReference(tenantId, provider, statementReference)
                .isPresent()) {
            throw new DuplicatePaymentStatementException(provider, statementReference);
        }

        PaymentStatementBatchEntity batch = new PaymentStatementBatchEntity();
        batch.setTenantId(tenantId);
        batch.setProvider(provider);
        batch.setStatementReference(statementReference);
        batch.setPeriodFrom(command.periodFrom());
        batch.setPeriodTo(command.periodTo());
        batch.setStatus(PaymentStatementBatchEntity.STATUS_IMPORTED);
        batch.setImportedByUserId(paymentAccessContext.requireUserId(tenantId));
        batchRepository.save(batch);

        String currencyCode = tenantQueryApi.getCurrencyCode(tenantId);
        int lineNumber = 1;
        for (StatementLineCommand lineCommand : command.lines()) {
            PaymentStatementLineEntity line = new PaymentStatementLineEntity();
            line.setTenantId(tenantId);
            line.setBatchId(batch.getId());
            line.setLineNumber(lineNumber++);
            line.setProviderReference(lineCommand.providerReference().trim());
            line.setAmount(lineCommand.amount());
            line.setCurrencyCode(
                    lineCommand.currencyCode() != null && !lineCommand.currencyCode().isBlank()
                            ? lineCommand.currencyCode().trim().toUpperCase(Locale.ROOT)
                            : currencyCode);
            line.setTransactionAt(lineCommand.transactionAt());
            line.setMatchStatus(PaymentStatementLineEntity.MATCH_PENDING);
            lineRepository.save(line);
        }

        return toBatchView(tenantId, batch, lineRepository.findByTenantIdAndBatchIdOrderByLineNumberAsc(
                tenantId, batch.getId()), List.of());
    }

    @Transactional
    public StatementBatchView processMatching(UUID batchId) {
        UUID tenantId = TenantContext.requireTenantId();
        PaymentStatementBatchEntity batch = batchRepository
                .findByTenantIdAndId(tenantId, batchId)
                .orElseThrow(() -> new UnknownPaymentStatementBatchException(batchId));

        List<PaymentStatementLineEntity> lines =
                lineRepository.findByTenantIdAndBatchIdOrderByLineNumberAsc(tenantId, batchId);
        Set<UUID> matchedPaymentIds = new HashSet<>();
        for (PaymentStatementLineEntity line : lines) {
            matchLine(tenantId, batch.getProvider(), line);
            if (line.getMatchedPaymentId() != null) {
                matchedPaymentIds.add(line.getMatchedPaymentId());
            }
        }

        batch.setStatus(PaymentStatementBatchEntity.STATUS_PROCESSED);
        batch.setMatchedAt(Instant.now());
        List<UnmatchedInternalPaymentView> unmatchedInternal = findUnmatchedInternalPayments(
                tenantId, batch, matchedPaymentIds);
        return toBatchView(tenantId, batch, lines, unmatchedInternal);
    }

    @Transactional(readOnly = true)
    public StatementBatchView getBatch(UUID batchId) {
        UUID tenantId = TenantContext.requireTenantId();
        PaymentStatementBatchEntity batch = batchRepository
                .findByTenantIdAndId(tenantId, batchId)
                .orElseThrow(() -> new UnknownPaymentStatementBatchException(batchId));
        List<PaymentStatementLineEntity> lines =
                lineRepository.findByTenantIdAndBatchIdOrderByLineNumberAsc(tenantId, batchId);
        Set<UUID> matchedPaymentIds = new HashSet<>();
        for (PaymentStatementLineEntity line : lines) {
            if (line.getMatchedPaymentId() != null) {
                matchedPaymentIds.add(line.getMatchedPaymentId());
            }
        }
        List<UnmatchedInternalPaymentView> unmatchedInternal =
                PaymentStatementBatchEntity.STATUS_PROCESSED.equals(batch.getStatus())
                        ? findUnmatchedInternalPayments(tenantId, batch, matchedPaymentIds)
                        : List.of();
        return toBatchView(tenantId, batch, lines, unmatchedInternal);
    }

    @Transactional
    public PaymentReconciliationView reconcilePayment(UUID paymentId, ReconcilePaymentCommand command) {
        UUID tenantId = TenantContext.requireTenantId();
        PaymentTransactionEntity payment = paymentTransactionRepository
                .findByTenantIdAndId(tenantId, paymentId)
                .orElseThrow(() -> new UnknownPaymentTransactionException(paymentId));
        if (!isSettledStatus(payment.getStatus())) {
            throw new PaymentNotReconcilableException(paymentId);
        }
        if (paymentReconciliationRepository
                .findByTenantIdAndPaymentTransactionId(tenantId, paymentId)
                .isPresent()) {
            throw new PaymentAlreadyReconciledException(paymentId);
        }

        String reference = command.reconciliationReference().trim();
        if (reference.isEmpty()) {
            throw new IllegalArgumentException("reconciliationReference is required");
        }
        if (reference.length() > 200) {
            throw new IllegalArgumentException("reconciliationReference must be at most 200 characters");
        }

        PaymentReconciliationEntity row = new PaymentReconciliationEntity();
        row.setTenantId(tenantId);
        row.setPaymentTransactionId(paymentId);
        row.setReconciliationReference(reference);
        row.setNotes(trimNotes(command.notes()));
        row.setReconciledByUserId(paymentAccessContext.requireUserId(tenantId));
        try {
            paymentReconciliationRepository.save(row);
        } catch (DataIntegrityViolationException ex) {
            throw new PaymentAlreadyReconciledException(paymentId);
        }
        return toReconciliationView(row);
    }

    private void matchLine(UUID tenantId, String provider, PaymentStatementLineEntity line) {
        var payment = paymentTransactionRepository.findByTenantIdAndProviderAndProviderReference(
                tenantId, provider, line.getProviderReference());
        if (payment.isEmpty()) {
            line.setMatchStatus(PaymentStatementLineEntity.MATCH_DISCREPANCY);
            line.setDiscrepancyType(PaymentStatementLineEntity.DISCREPANCY_UNMATCHED_STATEMENT);
            line.setMatchedPaymentId(null);
            return;
        }
        PaymentTransactionEntity entity = payment.get();
        if (!isSettledStatus(entity.getStatus())) {
            line.setMatchStatus(PaymentStatementLineEntity.MATCH_DISCREPANCY);
            line.setDiscrepancyType(PaymentStatementLineEntity.DISCREPANCY_UNMATCHED_STATEMENT);
            line.setMatchedPaymentId(null);
            return;
        }
        if (!entity.getCurrencyCode().equalsIgnoreCase(line.getCurrencyCode())) {
            line.setMatchStatus(PaymentStatementLineEntity.MATCH_DISCREPANCY);
            line.setDiscrepancyType(PaymentStatementLineEntity.DISCREPANCY_CURRENCY_MISMATCH);
            line.setMatchedPaymentId(null);
            return;
        }
        line.setMatchedPaymentId(entity.getId());
        if (entity.getAmount().compareTo(line.getAmount()) != 0) {
            line.setMatchStatus(PaymentStatementLineEntity.MATCH_DISCREPANCY);
            line.setDiscrepancyType(PaymentStatementLineEntity.DISCREPANCY_AMOUNT_MISMATCH);
        } else {
            line.setMatchStatus(PaymentStatementLineEntity.MATCH_MATCHED);
            line.setDiscrepancyType(null);
        }
    }

    private List<UnmatchedInternalPaymentView> findUnmatchedInternalPayments(
            UUID tenantId, PaymentStatementBatchEntity batch, Set<UUID> matchedPaymentIds) {
        ZoneId zone = resolveZone(tenantId);
        Instant fromInstant = batch.getPeriodFrom().atStartOfDay(zone).toInstant();
        Instant toExclusive = batch.getPeriodTo().plusDays(1).atStartOfDay(zone).toInstant();
        List<PaymentTransactionEntity> internal = paymentTransactionRepository.findSettledByProviderReceivedBetween(
                tenantId, batch.getProvider(), fromInstant, toExclusive);
        List<UnmatchedInternalPaymentView> result = new ArrayList<>();
        for (PaymentTransactionEntity payment : internal) {
            if (!matchedPaymentIds.contains(payment.getId())) {
                result.add(new UnmatchedInternalPaymentView(
                        payment.getId(), payment.getProviderReference(), payment.getAmount(), payment.getCurrencyCode()));
            }
        }
        return result;
    }

    private StatementBatchView toBatchView(
            UUID tenantId,
            PaymentStatementBatchEntity batch,
            List<PaymentStatementLineEntity> lines,
            List<UnmatchedInternalPaymentView> unmatchedInternal) {
        int matchedCount = 0;
        int discrepancyCount = 0;
        for (PaymentStatementLineEntity line : lines) {
            if (PaymentStatementLineEntity.MATCH_MATCHED.equals(line.getMatchStatus())) {
                matchedCount++;
            } else if (PaymentStatementLineEntity.MATCH_DISCREPANCY.equals(line.getMatchStatus())) {
                discrepancyCount++;
            }
        }
        return new StatementBatchView(
                batch.getId(),
                batch.getProvider(),
                batch.getStatementReference(),
                batch.getPeriodFrom(),
                batch.getPeriodTo(),
                batch.getStatus(),
                batch.getImportedAt(),
                batch.getMatchedAt(),
                matchedCount,
                discrepancyCount,
                unmatchedInternal.size(),
                lines.stream().map(this::toLineView).toList(),
                unmatchedInternal);
    }

    private StatementLineView toLineView(PaymentStatementLineEntity line) {
        return new StatementLineView(
                line.getId(),
                line.getLineNumber(),
                line.getProviderReference(),
                line.getAmount(),
                line.getCurrencyCode(),
                line.getTransactionAt(),
                line.getMatchStatus(),
                line.getDiscrepancyType(),
                line.getMatchedPaymentId());
    }

    private static PaymentReconciliationView toReconciliationView(PaymentReconciliationEntity row) {
        return new PaymentReconciliationView(
                row.getId(),
                row.getPaymentTransactionId(),
                row.getReconciliationReference(),
                row.getStatus(),
                row.getNotes(),
                row.getReconciledByUserId(),
                row.getReconciledAt());
    }

    private static boolean isSettledStatus(String status) {
        return PaymentTransactionEntity.STATUS_VERIFIED.equals(status)
                || PaymentRefundService.STATUS_PARTIALLY_REFUNDED.equals(status)
                || PaymentRefundService.STATUS_REFUNDED.equals(status);
    }

    private static void validateImport(ImportStatementCommand command) {
        if (command.provider() == null || command.provider().isBlank()) {
            throw new IllegalArgumentException("provider is required");
        }
        if (command.statementReference() == null || command.statementReference().isBlank()) {
            throw new IllegalArgumentException("statementReference is required");
        }
        if (command.periodFrom() == null || command.periodTo() == null) {
            throw new IllegalArgumentException("periodFrom and periodTo are required");
        }
        if (command.periodTo().isBefore(command.periodFrom())) {
            throw new IllegalArgumentException("periodTo must not be before periodFrom");
        }
        if (command.lines() == null || command.lines().isEmpty()) {
            throw new IllegalArgumentException("lines must not be empty");
        }
        for (StatementLineCommand line : command.lines()) {
            if (line.providerReference() == null || line.providerReference().isBlank()) {
                throw new IllegalArgumentException("providerReference is required on each line");
            }
            if (line.amount() == null || line.amount().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("amount must be positive on each line");
            }
            if (line.transactionAt() == null) {
                throw new IllegalArgumentException("transactionAt is required on each line");
            }
        }
    }

    private static String trimNotes(String notes) {
        if (notes == null) {
            return null;
        }
        String trimmed = notes.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private ZoneId resolveZone(UUID tenantId) {
        try {
            return ZoneId.of(tenantQueryApi.getTimezone(tenantId));
        } catch (Exception ex) {
            return ZoneId.of("UTC");
        }
    }

    public record StatementLineCommand(
            String providerReference, BigDecimal amount, String currencyCode, Instant transactionAt) {}

    public record ImportStatementCommand(
            String provider,
            String statementReference,
            LocalDate periodFrom,
            LocalDate periodTo,
            List<StatementLineCommand> lines) {}

    public record ReconcilePaymentCommand(String reconciliationReference, String notes) {}

    public record StatementLineView(
            UUID id,
            int lineNumber,
            String providerReference,
            BigDecimal amount,
            String currencyCode,
            Instant transactionAt,
            String matchStatus,
            String discrepancyType,
            UUID matchedPaymentId) {}

    public record UnmatchedInternalPaymentView(
            UUID paymentId, String providerReference, BigDecimal amount, String currencyCode) {}

    public record StatementBatchView(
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
            List<StatementLineView> lines,
            List<UnmatchedInternalPaymentView> unmatchedInternalPayments) {}

    public record PaymentReconciliationView(
            UUID id,
            UUID paymentTransactionId,
            String reconciliationReference,
            String status,
            String notes,
            UUID reconciledByUserId,
            Instant reconciledAt) {}
}
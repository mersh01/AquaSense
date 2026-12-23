package com.aquasense.payment.application;

import com.aquasense.billing.api.BillingReceivablesQueryApi;
import com.aquasense.payment.infrastructure.FinancialLedgerEntryEntity;
import com.aquasense.payment.infrastructure.FinancialLedgerEntryRepository;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.shared.events.InvoiceCancelledForLedgerEvent;
import com.aquasense.shared.events.InvoiceIssuedForLedgerEvent;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Service
public class FinancialLedgerService {

    private final FinancialLedgerEntryRepository ledgerEntryRepository;
    private final BillingReceivablesQueryApi billingReceivablesQueryApi;
    private final TenantQueryApi tenantQueryApi;

    public FinancialLedgerService(
            FinancialLedgerEntryRepository ledgerEntryRepository,
            BillingReceivablesQueryApi billingReceivablesQueryApi,
            TenantQueryApi tenantQueryApi) {
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.billingReceivablesQueryApi = billingReceivablesQueryApi;
        this.tenantQueryApi = tenantQueryApi;
    }

    @Transactional
    public void recordInvoiceIssued(InvoiceIssuedForLedgerEvent event) {
        appendEntry(
                event.tenantId(),
                event.customerId(),
                FinancialLedgerEntryEntity.TYPE_INVOICE_RECEIVABLE,
                event.totalAmount(),
                event.currencyCode(),
                FinancialLedgerEntryEntity.MODULE_BILLING,
                event.invoiceId(),
                event.invoiceNumber(),
                event.effectiveAt());
    }

    @Transactional
    public void recordInvoiceCancelled(InvoiceCancelledForLedgerEvent event) {
        appendEntry(
                event.tenantId(),
                event.customerId(),
                FinancialLedgerEntryEntity.TYPE_INVOICE_RECEIVABLE_REVERSAL,
                event.reversalAmount().negate(),
                event.currencyCode(),
                FinancialLedgerEntryEntity.MODULE_BILLING,
                event.invoiceId(),
                event.invoiceNumber(),
                event.effectiveAt());
    }

    @Transactional
    public void recordPaymentCollection(
            UUID tenantId,
            UUID customerId,
            UUID paymentId,
            String providerReference,
            BigDecimal amount,
            String currencyCode,
            Instant effectiveAt) {
        appendEntry(
                tenantId,
                customerId,
                FinancialLedgerEntryEntity.TYPE_PAYMENT_COLLECTION,
                amount.negate(),
                currencyCode,
                FinancialLedgerEntryEntity.MODULE_PAYMENT,
                paymentId,
                providerReference,
                effectiveAt);
    }

    @Transactional
    public void recordPaymentRefund(
            UUID tenantId,
            UUID customerId,
            UUID refundId,
            String reasonCode,
            BigDecimal amount,
            String currencyCode,
            Instant effectiveAt) {
        appendEntry(
                tenantId,
                customerId,
                FinancialLedgerEntryEntity.TYPE_PAYMENT_REFUND,
                amount,
                currencyCode,
                FinancialLedgerEntryEntity.MODULE_PAYMENT,
                refundId,
                reasonCode,
                effectiveAt);
    }

    @Transactional(readOnly = true)
    public Page<FinancialLedgerEntryEntity> list(
            UUID customerId, LocalDate fromDate, LocalDate toDate, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        if (fromDate == null && toDate == null) {
            if (customerId != null) {
                return ledgerEntryRepository.findByTenantIdAndCustomerIdOrderByEffectiveAtDescCreatedAtDesc(
                        tenantId, customerId, pageable);
            }
            return ledgerEntryRepository.findByTenantIdOrderByEffectiveAtDescCreatedAtDesc(tenantId, pageable);
        }
        ZoneId zone = resolveZone(tenantId);
        LocalDate effectiveFrom = fromDate != null ? fromDate : LocalDate.of(1970, 1, 1);
        LocalDate effectiveTo = toDate != null ? toDate : LocalDate.now(zone).plusDays(1);
        if (effectiveTo.isBefore(effectiveFrom)) {
            throw new IllegalArgumentException("toDate must not be before fromDate");
        }
        Instant fromInstant = effectiveFrom.atStartOfDay(zone).toInstant();
        Instant toExclusive = effectiveTo.plusDays(1).atStartOfDay(zone).toInstant();
        return ledgerEntryRepository.findInEffectiveRange(
                tenantId, customerId, fromInstant, toExclusive, pageable);
    }

    public static final int MAX_LEDGER_EXPORT_ROWS = 5_000;

    @Transactional(readOnly = true)
    public String exportCsv(UUID customerId, LocalDate fromDate, LocalDate toDate) {
        Page<FinancialLedgerEntryEntity> page =
                list(customerId, fromDate, toDate, PageRequest.of(0, MAX_LEDGER_EXPORT_ROWS));
        StringBuilder csv = new StringBuilder();
        csv.append("id,customerId,entryType,signedAmount,currencyCode,referenceCode,effectiveAt\n");
        for (FinancialLedgerEntryEntity entry : page.getContent()) {
            csv.append(entry.getId())
                    .append(',')
                    .append(entry.getCustomerId())
                    .append(',')
                    .append(escapeCsv(entry.getEntryType()))
                    .append(',')
                    .append(entry.getSignedAmount())
                    .append(',')
                    .append(escapeCsv(entry.getCurrencyCode()))
                    .append(',')
                    .append(escapeCsv(entry.getReferenceCode()))
                    .append(',')
                    .append(entry.getEffectiveAt())
                    .append('\n');
        }
        return csv.toString();
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    @Transactional(readOnly = true)
    public ReconciliationReport reconcile(UUID customerId, LocalDate asOfDate) {
        UUID tenantId = TenantContext.requireTenantId();
        ZoneId zone = resolveZone(tenantId);
        LocalDate asOf = asOfDate != null ? asOfDate : LocalDate.now(zone);
        Instant cutoffExclusive = asOf.plusDays(1).atStartOfDay(zone).toInstant();
        BigDecimal ledgerNetReceivable =
                ledgerEntryRepository.sumSignedAmountBefore(tenantId, customerId, cutoffExclusive);
        BillingReceivablesQueryApi.ReceivablesAgingReport aging =
                billingReceivablesQueryApi.summarizeAging(tenantId, customerId, null, asOf);
        BigDecimal difference = ledgerNetReceivable.subtract(aging.totalOutstanding());
        return new ReconciliationReport(
                asOf,
                tenantQueryApi.getCurrencyCode(tenantId),
                ledgerNetReceivable,
                aging.totalOutstanding(),
                difference);
    }

    private void appendEntry(
            UUID tenantId,
            UUID customerId,
            String entryType,
            BigDecimal signedAmount,
            String currencyCode,
            String sourceModule,
            UUID sourceEntityId,
            String referenceCode,
            Instant effectiveAt) {
        if (ledgerEntryRepository
                .findByTenantIdAndEntryTypeAndSourceModuleAndSourceEntityId(
                        tenantId, entryType, sourceModule, sourceEntityId)
                .isPresent()) {
            return;
        }
        FinancialLedgerEntryEntity entry = new FinancialLedgerEntryEntity();
        entry.setTenantId(tenantId);
        entry.setCustomerId(customerId);
        entry.setEntryType(entryType);
        entry.setSignedAmount(signedAmount);
        entry.setCurrencyCode(currencyCode);
        entry.setSourceModule(sourceModule);
        entry.setSourceEntityId(sourceEntityId);
        entry.setReferenceCode(referenceCode);
        entry.setEffectiveAt(effectiveAt != null ? effectiveAt : Instant.now());
        try {
            ledgerEntryRepository.save(entry);
        } catch (DataIntegrityViolationException ex) {
            if (!isDuplicateLedgerSourceEntry(ex)) {
                throw ex;
            }
        }
    }

    private static boolean isDuplicateLedgerSourceEntry(DataIntegrityViolationException ex) {
        Throwable current = ex;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.contains("uq_financial_ledger_source_entry")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private ZoneId resolveZone(UUID tenantId) {
        try {
            return ZoneId.of(tenantQueryApi.getTimezone(tenantId));
        } catch (Exception ex) {
            return ZoneId.of("UTC");
        }
    }

    public record ReconciliationReport(
            LocalDate asOfDate,
            String currencyCode,
            BigDecimal ledgerNetReceivable,
            BigDecimal agingOutstanding,
            BigDecimal difference) {}
}
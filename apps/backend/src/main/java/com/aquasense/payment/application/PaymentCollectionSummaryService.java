package com.aquasense.payment.application;

import com.aquasense.payment.infrastructure.PaymentTransactionEntity;
import com.aquasense.payment.infrastructure.PaymentTransactionRepository;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

@Service
public class PaymentCollectionSummaryService {

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final TenantQueryApi tenantQueryApi;

    public PaymentCollectionSummaryService(
            PaymentTransactionRepository paymentTransactionRepository, TenantQueryApi tenantQueryApi) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.tenantQueryApi = tenantQueryApi;
    }

    @Transactional(readOnly = true)
    public CollectionSummary summarize(LocalDate fromDate, LocalDate toDate, UUID customerId) {
        UUID tenantId = TenantContext.requireTenantId();
        ZoneId zone = resolveZone(tenantId);
        LocalDate effectiveTo = toDate != null ? toDate : LocalDate.now(zone);
        LocalDate effectiveFrom = fromDate != null ? fromDate : effectiveTo.minusDays(30);
        if (effectiveTo.isBefore(effectiveFrom)) {
            throw new IllegalArgumentException("toDate must not be before fromDate");
        }
        Instant fromInstant = effectiveFrom.atStartOfDay(zone).toInstant();
        Instant toExclusive = effectiveTo.plusDays(1).atStartOfDay(zone).toInstant();
        BigDecimal totalCollected = paymentTransactionRepository.sumVerifiedAmountReceivedBetween(
                tenantId,
                PaymentTransactionEntity.STATUS_VERIFIED,
                fromInstant,
                toExclusive,
                customerId);
        long paymentCount = paymentTransactionRepository.countVerifiedReceivedBetween(
                tenantId,
                PaymentTransactionEntity.STATUS_VERIFIED,
                fromInstant,
                toExclusive,
                customerId);
        return new CollectionSummary(
                effectiveFrom,
                effectiveTo,
                tenantQueryApi.getCurrencyCode(tenantId),
                paymentCount,
                totalCollected);
    }

    private ZoneId resolveZone(UUID tenantId) {
        try {
            return ZoneId.of(tenantQueryApi.getTimezone(tenantId));
        } catch (Exception ex) {
            return ZoneId.of("UTC");
        }
    }

    public record CollectionSummary(
            LocalDate fromDate, LocalDate toDate, String currencyCode, long paymentCount, BigDecimal totalCollected) {}
}
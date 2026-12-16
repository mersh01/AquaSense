package com.aquasense.shared.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record InvoiceCancelledForLedgerEvent(
        UUID tenantId,
        UUID customerId,
        UUID invoiceId,
        String invoiceNumber,
        BigDecimal reversalAmount,
        String currencyCode,
        Instant effectiveAt) {}
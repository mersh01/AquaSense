package com.aquasense.shared.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record InvoiceIssuedForLedgerEvent(
        UUID tenantId,
        UUID customerId,
        UUID invoiceId,
        String invoiceNumber,
        BigDecimal totalAmount,
        String currencyCode,
        Instant effectiveAt) {}
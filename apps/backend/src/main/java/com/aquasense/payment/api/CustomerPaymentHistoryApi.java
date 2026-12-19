package com.aquasense.payment.api;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface CustomerPaymentHistoryApi {

    Page<Payment> history(UUID customerId, Pageable pageable);

    record Payment(
            UUID id,
            String provider,
            String providerReference,
            BigDecimal amount,
            String currencyCode,
            String status,
            Instant receivedAt,
            Instant verifiedAt,
            Instant createdAt) {}
}

package com.aquasense.customer.api;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CustomerSelfServiceApi {

    Page<Connection> connections(UUID customerId, Pageable pageable);

    Optional<Instant> currentOwnershipStart(UUID customerId, UUID connectionId);

    void updateContact(UUID customerId, String phone, String email, String address);

    record Connection(
            UUID id, String connectionNumber, String status, String serviceAddress,
            BigDecimal serviceLatitude, BigDecimal serviceLongitude) {}
}

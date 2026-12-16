package com.aquasense.customer.api;

import java.util.Optional;
import java.util.UUID;

public interface CustomerUserLinkQueryApi {

    Optional<UUID> findActiveCustomerIdForUser(UUID tenantId, UUID userId);
}
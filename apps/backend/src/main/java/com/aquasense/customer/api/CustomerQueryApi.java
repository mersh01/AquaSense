package com.aquasense.customer.api;

import java.util.UUID;

public interface CustomerQueryApi {

    void requireCustomerInTenant(UUID tenantId, UUID customerId);
}
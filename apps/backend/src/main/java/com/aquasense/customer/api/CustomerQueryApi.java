package com.aquasense.customer.api;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerQueryApi {

    void requireCustomerInTenant(UUID tenantId, UUID customerId);

    Optional<CustomerSummaryRef> findCustomerSummary(UUID tenantId, UUID customerId);

    List<CustomerAccountRef> listCustomerAccounts(UUID tenantId, UUID customerId);

    java.util.Optional<CustomerAccountBillingRef> findCustomerAccount(UUID tenantId, UUID accountId);

    record CustomerSummaryRef(
            UUID id,
            String customerNumber,
            String customerType,
            String fullName,
            String phone,
            String email,
            String address,
            String status) {}

    record CustomerAccountRef(
            UUID id,
            UUID customerId,
            String accountNumber,
            String accountType,
            String status,
            Instant openedAt,
            String billingCustomerClass) {}

    record CustomerAccountBillingRef(UUID id, UUID customerId, String billingCustomerClass) {}
}
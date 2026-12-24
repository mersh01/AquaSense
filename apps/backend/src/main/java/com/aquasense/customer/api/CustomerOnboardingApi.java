package com.aquasense.customer.api;

import java.util.Optional;
import java.util.UUID;

public interface CustomerOnboardingApi {

    Optional<AccountLinkTarget> findAccountLinkTarget(UUID tenantId, String accountNumber);

    record AccountLinkTarget(UUID customerId, String customerPhoneE164) {}
}
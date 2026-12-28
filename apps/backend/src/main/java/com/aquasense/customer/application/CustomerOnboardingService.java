package com.aquasense.customer.application;

import com.aquasense.customer.api.CustomerOnboardingApi;
import com.aquasense.customer.infrastructure.CustomerAccountRepository;
import com.aquasense.customer.infrastructure.CustomerEntity;
import com.aquasense.customer.infrastructure.CustomerRepository;
import com.aquasense.shared.phone.PhoneE164;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class CustomerOnboardingService implements CustomerOnboardingApi {

    private final CustomerAccountRepository accounts;
    private final CustomerRepository customers;
    private final TenantDatabaseSynchronization tenantDb;

    public CustomerOnboardingService(
            CustomerAccountRepository accounts,
            CustomerRepository customers,
            TenantDatabaseSynchronization tenantDb) {
        this.accounts = accounts;
        this.customers = customers;
        this.tenantDb = tenantDb;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AccountLinkTarget> findAccountLinkTarget(UUID tenantId, String accountNumber) {
        if (accountNumber == null || accountNumber.isBlank()) {
            return Optional.empty();
        }
        tenantDb.setLocalTenant(tenantId);
        return accounts.findByTenantIdAndAccountNumber(tenantId, accountNumber.trim())
                .flatMap(account -> customers.findByTenantIdAndId(tenantId, account.getCustomerId())
                        .map(customer -> toTarget(customer)));
    }

    private AccountLinkTarget toTarget(CustomerEntity customer) {
        String phone = customer.getPhone();
        if (phone == null || phone.isBlank()) {
            return new AccountLinkTarget(customer.getId(), null);
        }
        try {
            return new AccountLinkTarget(customer.getId(), PhoneE164.normalize(phone));
        } catch (RuntimeException ex) {
            return new AccountLinkTarget(customer.getId(), null);
        }
    }
}
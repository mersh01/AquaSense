package com.aquasense.customer.application;

import com.aquasense.customer.api.CustomerQueryApi;
import com.aquasense.customer.infrastructure.CustomerAccountRepository;
import com.aquasense.customer.infrastructure.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class CustomerQueryService implements CustomerQueryApi {

    private final CustomerRepository customerRepository;
    private final CustomerAccountRepository customerAccountRepository;

    public CustomerQueryService(
            CustomerRepository customerRepository, CustomerAccountRepository customerAccountRepository) {
        this.customerRepository = customerRepository;
        this.customerAccountRepository = customerAccountRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public void requireCustomerInTenant(UUID tenantId, UUID customerId) {
        customerRepository
                .findByTenantIdAndId(tenantId, customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerSummaryRef> findCustomerSummary(UUID tenantId, UUID customerId) {
        return customerRepository
                .findByTenantIdAndId(tenantId, customerId)
                .map(c -> new CustomerSummaryRef(
                        c.getId(),
                        c.getCustomerNumber(),
                        c.getCustomerType(),
                        c.getFullName(),
                        c.getPhone(),
                        c.getEmail(),
                        c.getAddress(),
                        c.getStatus()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<CustomerAccountRef> listCustomerAccounts(UUID tenantId, UUID customerId) {
        return customerAccountRepository
                .findByTenantIdAndCustomerIdOrderByOpenedAtAsc(tenantId, customerId)
                .stream()
                .map(a -> new CustomerAccountRef(
                        a.getId(),
                        a.getCustomerId(),
                        a.getAccountNumber(),
                        a.getAccountType(),
                        a.getStatus(),
                        a.getOpenedAt(),
                        a.getBillingCustomerClass()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerAccountBillingRef> findCustomerAccount(UUID tenantId, UUID accountId) {
        return customerAccountRepository
                .findByTenantIdAndId(tenantId, accountId)
                .map(a -> new CustomerAccountBillingRef(a.getId(), a.getCustomerId(), a.getBillingCustomerClass()));
    }
}
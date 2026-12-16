package com.aquasense.customer.application;

import com.aquasense.customer.api.CustomerQueryApi;
import com.aquasense.customer.infrastructure.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CustomerQueryService implements CustomerQueryApi {

    private final CustomerRepository customerRepository;

    public CustomerQueryService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public void requireCustomerInTenant(UUID tenantId, UUID customerId) {
        customerRepository
                .findByTenantIdAndId(tenantId, customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId));
    }
}
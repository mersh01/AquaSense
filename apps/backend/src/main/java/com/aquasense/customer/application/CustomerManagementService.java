package com.aquasense.customer.application;

import com.aquasense.customer.infrastructure.CustomerEntity;
import com.aquasense.customer.infrastructure.CustomerRepository;
import com.aquasense.platform.api.TenantWorkloadQuotaApi;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CustomerManagementService {

    public static final String STATUS_ACTIVE = "ACTIVE";

    private final CustomerRepository customerRepository;
    private final CustomerAccountManagementService accountManagementService;
    private final TenantWorkloadQuotaApi workloadQuotaApi;

    public CustomerManagementService(
            CustomerRepository customerRepository,
            CustomerAccountManagementService accountManagementService,
            TenantWorkloadQuotaApi workloadQuotaApi) {
        this.customerRepository = customerRepository;
        this.accountManagementService = accountManagementService;
        this.workloadQuotaApi = workloadQuotaApi;
    }

    @Transactional(readOnly = true)
    public Page<CustomerEntity> list(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return customerRepository.findByTenantId(tenantId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<CustomerEntity> search(
            String q, String status, String customerType, UUID organizationUnitId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return customerRepository.search(tenantId, q, status, customerType, organizationUnitId, pageable);
    }

    @Transactional(readOnly = true)
    public CustomerEntity get(UUID customerId) {
        UUID tenantId = TenantContext.requireTenantId();
        return customerRepository
                .findByTenantIdAndId(tenantId, customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId));
    }

    @Transactional
    public CustomerEntity create(
            String customerNumber,
            String customerType,
            String fullName,
            String phone,
            String email,
            String address) {
        UUID tenantId = TenantContext.requireTenantId();
        workloadQuotaApi.assertCanAdd(tenantId, TenantWorkloadQuotaApi.WorkloadResource.CUSTOMERS);
        if (customerRepository.existsByTenantIdAndCustomerNumber(tenantId, customerNumber)) {
            throw new DuplicateCustomerNumberException(customerNumber);
        }
        CustomerEntity entity = new CustomerEntity();
        entity.setTenantId(tenantId);
        entity.setCustomerNumber(customerNumber);
        entity.setCustomerType(customerType);
        entity.setFullName(fullName);
        entity.setPhone(phone);
        entity.setEmail(email);
        entity.setAddress(address);
        entity.setStatus(STATUS_ACTIVE);
        CustomerEntity saved = customerRepository.save(entity);
        accountManagementService.openDefaultAccount(tenantId, saved.getId(), customerNumber);
        return saved;
    }

    @Transactional
    public CustomerEntity update(
            UUID customerId,
            String fullName,
            String phone,
            String email,
            String address,
            String status) {
        CustomerEntity entity = get(customerId);
        if (fullName != null) {
            entity.setFullName(fullName);
        }
        if (phone != null) {
            entity.setPhone(phone);
        }
        if (email != null) {
            entity.setEmail(email);
        }
        if (address != null) {
            entity.setAddress(address);
        }
        if (status != null) {
            validateStatus(status);
            entity.setStatus(status);
        }
        return entity;
    }

    private static void validateStatus(String status) {
        if (!status.equals("ACTIVE") && !status.equals("INACTIVE") && !status.equals("SUSPENDED")) {
            throw new InvalidCustomerStatusException(status);
        }
    }
}
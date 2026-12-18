package com.aquasense.customer.application;

import com.aquasense.customer.infrastructure.CustomerAccountEntity;
import com.aquasense.customer.infrastructure.CustomerAccountRepository;
import com.aquasense.customer.infrastructure.CustomerRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class CustomerAccountManagementService {

    public static final String ACCOUNT_TYPE_WATER = "WATER";
    public static final String STATUS_ACTIVE = "ACTIVE";

    private final CustomerAccountRepository accountRepository;
    private final CustomerRepository customerRepository;
    private final CustomerAccountOwnershipService ownershipService;

    public CustomerAccountManagementService(
            CustomerAccountRepository accountRepository,
            CustomerRepository customerRepository,
            CustomerAccountOwnershipService ownershipService) {
        this.accountRepository = accountRepository;
        this.customerRepository = customerRepository;
        this.ownershipService = ownershipService;
    }

    @Transactional(readOnly = true)
    public List<CustomerAccountEntity> listForCustomer(UUID customerId) {
        UUID tenantId = TenantContext.requireTenantId();
        requireCustomer(tenantId, customerId);
        return accountRepository.findByTenantIdAndCustomerIdOrderByOpenedAtAsc(tenantId, customerId);
    }

    @Transactional
    public CustomerAccountEntity openDefaultAccount(UUID tenantId, UUID customerId, String customerNumber) {
        String accountNumber = customerNumber + "-A1";
        if (accountRepository.existsByTenantIdAndAccountNumber(tenantId, accountNumber)) {
            throw new DuplicateAccountNumberException(accountNumber);
        }
        CustomerAccountEntity account = new CustomerAccountEntity();
        account.setTenantId(tenantId);
        account.setCustomerId(customerId);
        account.setAccountNumber(accountNumber);
        account.setAccountType(ACCOUNT_TYPE_WATER);
        account.setStatus(STATUS_ACTIVE);
        CustomerAccountEntity saved = accountRepository.save(account);
        ownershipService.recordInitialOwnership(saved);
        return saved;
    }

    @Transactional
    public CustomerAccountEntity updateBillingCustomerClass(
            UUID customerId, UUID accountId, String billingCustomerClass) {
        UUID tenantId = TenantContext.requireTenantId();
        requireCustomer(tenantId, customerId);
        CustomerAccountEntity account = accountRepository
                .findByTenantIdAndId(tenantId, accountId)
                .orElseThrow(() -> new CustomerAccountNotFoundException(accountId));
        if (!account.getCustomerId().equals(customerId)) {
            throw new CustomerAccountMismatchException(accountId, customerId);
        }
        account.setBillingCustomerClass(normalizeBillingClass(billingCustomerClass));
        return account;
    }

    @Transactional
    public CustomerAccountEntity openAdditionalAccount(
            UUID customerId, String accountNumber, String accountType) {
        UUID tenantId = TenantContext.requireTenantId();
        requireCustomer(tenantId, customerId);
        if (accountRepository.existsByTenantIdAndAccountNumber(tenantId, accountNumber)) {
            throw new DuplicateAccountNumberException(accountNumber);
        }
        validateAccountType(accountType);
        CustomerAccountEntity account = new CustomerAccountEntity();
        account.setTenantId(tenantId);
        account.setCustomerId(customerId);
        account.setAccountNumber(accountNumber);
        account.setAccountType(accountType);
        account.setStatus(STATUS_ACTIVE);
        CustomerAccountEntity saved = accountRepository.save(account);
        ownershipService.recordInitialOwnership(saved);
        return saved;
    }

    private void requireCustomer(UUID tenantId, UUID customerId) {
        customerRepository
                .findByTenantIdAndId(tenantId, customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId));
    }

    private static void validateAccountType(String accountType) {
        if (!accountType.equals("WATER") && !accountType.equals("SEWER") && !accountType.equals("COMBINED")) {
            throw new IllegalArgumentException("Invalid account type: " + accountType);
        }
    }

    static String normalizeBillingClass(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 50) {
            throw new IllegalArgumentException("billingCustomerClass must be at most 50 characters");
        }
        return trimmed.toUpperCase();
    }
}
package com.aquasense.customer.application;

import com.aquasense.customer.infrastructure.CustomerAccountEntity;
import com.aquasense.customer.infrastructure.CustomerAccountOwnershipHistoryEntity;
import com.aquasense.customer.infrastructure.CustomerAccountOwnershipHistoryRepository;
import com.aquasense.customer.infrastructure.CustomerAccountRepository;
import com.aquasense.customer.infrastructure.CustomerRepository;
import com.aquasense.customer.infrastructure.ServiceConnectionEntity;
import com.aquasense.customer.infrastructure.ServiceConnectionRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class CustomerAccountOwnershipService {

    private final CustomerAccountRepository accountRepository;
    private final CustomerAccountOwnershipHistoryRepository ownershipHistoryRepository;
    private final CustomerRepository customerRepository;
    private final ServiceConnectionRepository serviceConnectionRepository;
    private final CustomerAccessContext customerAccessContext;

    public CustomerAccountOwnershipService(
            CustomerAccountRepository accountRepository,
            CustomerAccountOwnershipHistoryRepository ownershipHistoryRepository,
            CustomerRepository customerRepository,
            ServiceConnectionRepository serviceConnectionRepository,
            CustomerAccessContext customerAccessContext) {
        this.accountRepository = accountRepository;
        this.ownershipHistoryRepository = ownershipHistoryRepository;
        this.customerRepository = customerRepository;
        this.serviceConnectionRepository = serviceConnectionRepository;
        this.customerAccessContext = customerAccessContext;
    }

    @Transactional
    public void recordInitialOwnership(CustomerAccountEntity account) {
        if (ownershipHistoryRepository
                .findByTenantIdAndAccountIdAndEffectiveUntilIsNull(account.getTenantId(), account.getId())
                .isPresent()) {
            return;
        }
        CustomerAccountOwnershipHistoryEntity period = new CustomerAccountOwnershipHistoryEntity();
        period.setTenantId(account.getTenantId());
        period.setAccountId(account.getId());
        period.setCustomerId(account.getCustomerId());
        period.setEffectiveFrom(account.getOpenedAt());
        ownershipHistoryRepository.save(period);
    }

    @Transactional(readOnly = true)
    public List<CustomerAccountOwnershipHistoryEntity> listOwnershipHistory(UUID accountId) {
        UUID tenantId = TenantContext.requireTenantId();
        requireAccount(tenantId, accountId);
        return ownershipHistoryRepository.findByTenantIdAndAccountIdOrderByEffectiveFromAsc(tenantId, accountId);
    }

    @Transactional
    public CustomerAccountEntity transferOwnership(
            UUID currentCustomerId,
            UUID accountId,
            UUID targetCustomerId,
            Instant effectiveFrom,
            String reason) {
        UUID tenantId = TenantContext.requireTenantId();
        if (targetCustomerId.equals(currentCustomerId)) {
            throw new InvalidAccountOwnershipTransferException("Target customer must differ from current owner");
        }
        if (effectiveFrom == null) {
            throw new InvalidAccountOwnershipTransferException("effectiveFrom is required");
        }
        requireCustomer(tenantId, currentCustomerId);
        requireCustomer(tenantId, targetCustomerId);

        CustomerAccountEntity account = requireAccountOwnedBy(tenantId, accountId, currentCustomerId);
        if (!CustomerAccountManagementService.STATUS_ACTIVE.equals(account.getStatus())) {
            throw new InvalidAccountOwnershipTransferException("Only active accounts can be transferred");
        }

        CustomerAccountOwnershipHistoryEntity openPeriod = ownershipHistoryRepository
                .findByTenantIdAndAccountIdAndEffectiveUntilIsNull(tenantId, accountId)
                .orElseThrow(() -> new InvalidAccountOwnershipTransferException("No open ownership period for account"));
        if (!effectiveFrom.isAfter(openPeriod.getEffectiveFrom())) {
            throw new InvalidAccountOwnershipTransferException(
                    "effectiveFrom must be after the current ownership period start");
        }

        UUID actingUserId = customerAccessContext.requireUserId(tenantId);
        openPeriod.setEffectiveUntil(effectiveFrom);
        openPeriod.setTransferredByUserId(actingUserId);
        ownershipHistoryRepository.saveAndFlush(openPeriod);

        CustomerAccountOwnershipHistoryEntity nextPeriod = new CustomerAccountOwnershipHistoryEntity();
        nextPeriod.setTenantId(tenantId);
        nextPeriod.setAccountId(accountId);
        nextPeriod.setCustomerId(targetCustomerId);
        nextPeriod.setEffectiveFrom(effectiveFrom);
        nextPeriod.setTransferReason(normalizeReason(reason));
        nextPeriod.setTransferredByUserId(actingUserId);
        ownershipHistoryRepository.save(nextPeriod);

        account.setCustomerId(targetCustomerId);
        accountRepository.save(account);

        List<ServiceConnectionEntity> connections =
                serviceConnectionRepository.findByTenantIdAndAccountId(tenantId, accountId);
        for (ServiceConnectionEntity connection : connections) {
            connection.setCustomerId(targetCustomerId);
        }
        serviceConnectionRepository.saveAll(connections);

        return account;
    }

    private CustomerAccountEntity requireAccount(UUID tenantId, UUID accountId) {
        return accountRepository
                .findByTenantIdAndId(tenantId, accountId)
                .orElseThrow(() -> new CustomerAccountNotFoundException(accountId));
    }

    private CustomerAccountEntity requireAccountOwnedBy(UUID tenantId, UUID accountId, UUID customerId) {
        CustomerAccountEntity account = requireAccount(tenantId, accountId);
        if (!account.getCustomerId().equals(customerId)) {
            throw new CustomerAccountMismatchException(accountId, customerId);
        }
        return account;
    }

    private void requireCustomer(UUID tenantId, UUID customerId) {
        customerRepository
                .findByTenantIdAndId(tenantId, customerId)
                .orElseThrow(() -> new CustomerNotFoundException(customerId));
    }

    private static String normalizeReason(String reason) {
        if (reason == null) {
            return null;
        }
        String trimmed = reason.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
package com.aquasense.customer.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerAccountRepository extends JpaRepository<CustomerAccountEntity, UUID> {

    List<CustomerAccountEntity> findByTenantIdAndCustomerIdOrderByOpenedAtAsc(UUID tenantId, UUID customerId);

    Optional<CustomerAccountEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndAccountNumber(UUID tenantId, String accountNumber);

    Optional<CustomerAccountEntity> findByTenantIdAndAccountNumber(UUID tenantId, String accountNumber);
}
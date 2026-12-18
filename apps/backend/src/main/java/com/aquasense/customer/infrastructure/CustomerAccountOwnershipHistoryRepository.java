package com.aquasense.customer.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerAccountOwnershipHistoryRepository
        extends JpaRepository<CustomerAccountOwnershipHistoryEntity, UUID> {

    List<CustomerAccountOwnershipHistoryEntity> findByTenantIdAndAccountIdOrderByEffectiveFromAsc(
            UUID tenantId, UUID accountId);

    Optional<CustomerAccountOwnershipHistoryEntity> findByTenantIdAndAccountIdAndEffectiveUntilIsNull(
            UUID tenantId, UUID accountId);
}
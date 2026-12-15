package com.aquasense.customer.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<CustomerEntity, UUID> {

    Page<CustomerEntity> findByTenantId(UUID tenantId, Pageable pageable);

    Optional<CustomerEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndCustomerNumber(UUID tenantId, String customerNumber);
}
package com.aquasense.customer.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<CustomerEntity, UUID> {

    Page<CustomerEntity> findByTenantId(UUID tenantId, Pageable pageable);

    @Query(
            """
            SELECT c FROM CustomerEntity c
            WHERE c.tenantId = :tenantId
            AND (:status IS NULL OR c.status = :status)
            AND (:customerType IS NULL OR c.customerType = :customerType)
            AND (
              :q IS NULL OR :q = ''
              OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
              OR LOWER(c.customerNumber) LIKE LOWER(CONCAT('%', :q, '%'))
            )
            AND (
              :organizationUnitId IS NULL
              OR c.id IN (
                SELECT sc.customerId FROM ServiceConnectionEntity sc
                WHERE sc.tenantId = :tenantId AND sc.organizationUnitId = :organizationUnitId
              )
            )
            """)
    Page<CustomerEntity> search(
            @Param("tenantId") UUID tenantId,
            @Param("q") String q,
            @Param("status") String status,
            @Param("customerType") String customerType,
            @Param("organizationUnitId") UUID organizationUnitId,
            Pageable pageable);

    Optional<CustomerEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    boolean existsByTenantIdAndCustomerNumber(UUID tenantId, String customerNumber);
}
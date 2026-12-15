package com.aquasense.billing.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BillingInvoiceSequenceRepository extends JpaRepository<BillingInvoiceSequenceEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM BillingInvoiceSequenceEntity s WHERE s.tenantId = :tenantId")
    Optional<BillingInvoiceSequenceEntity> findByTenantIdForUpdate(@Param("tenantId") UUID tenantId);
}
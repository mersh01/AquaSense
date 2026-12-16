package com.aquasense.payment.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface FinancialLedgerEntryRepository extends JpaRepository<FinancialLedgerEntryEntity, UUID> {

    Optional<FinancialLedgerEntryEntity> findByTenantIdAndEntryTypeAndSourceModuleAndSourceEntityId(
            UUID tenantId, String entryType, String sourceModule, UUID sourceEntityId);

    Page<FinancialLedgerEntryEntity> findByTenantIdOrderByEffectiveAtDescCreatedAtDesc(
            UUID tenantId, Pageable pageable);

    Page<FinancialLedgerEntryEntity> findByTenantIdAndCustomerIdOrderByEffectiveAtDescCreatedAtDesc(
            UUID tenantId, UUID customerId, Pageable pageable);

    @Query(
            """
            SELECT e FROM FinancialLedgerEntryEntity e
            WHERE e.tenantId = :tenantId
              AND (:customerId IS NULL OR e.customerId = :customerId)
              AND e.effectiveAt >= :fromInstant
              AND e.effectiveAt < :toExclusive
            ORDER BY e.effectiveAt DESC, e.createdAt DESC
            """)
    Page<FinancialLedgerEntryEntity> findInEffectiveRange(
            @Param("tenantId") UUID tenantId,
            @Param("customerId") UUID customerId,
            @Param("fromInstant") Instant fromInstant,
            @Param("toExclusive") Instant toExclusive,
            Pageable pageable);

    @Query(
            """
            SELECT COALESCE(SUM(e.signedAmount), 0) FROM FinancialLedgerEntryEntity e
            WHERE e.tenantId = :tenantId
              AND (:customerId IS NULL OR e.customerId = :customerId)
              AND e.effectiveAt < :cutoffExclusive
            """)
    BigDecimal sumSignedAmountBefore(
            @Param("tenantId") UUID tenantId,
            @Param("customerId") UUID customerId,
            @Param("cutoffExclusive") Instant cutoffExclusive);
}
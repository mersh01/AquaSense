package com.aquasense.payment.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransactionEntity, UUID> {

    Optional<PaymentTransactionEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PaymentTransactionEntity p WHERE p.tenantId = :tenantId AND p.id = :id")
    Optional<PaymentTransactionEntity> findByTenantIdAndIdForUpdate(
            @Param("tenantId") UUID tenantId, @Param("id") UUID id);

    Optional<PaymentTransactionEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    Optional<PaymentTransactionEntity> findByTenantIdAndProviderAndProviderReference(
            UUID tenantId, String provider, String providerReference);

    Page<PaymentTransactionEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    Page<PaymentTransactionEntity> findByTenantIdAndCustomerIdOrderByCreatedAtDesc(
            UUID tenantId, UUID customerId, Pageable pageable);

    @Query(
            """
            SELECT COALESCE(SUM(p.amount), 0) FROM PaymentTransactionEntity p
            WHERE p.tenantId = :tenantId
              AND p.status = :status
              AND p.receivedAt >= :fromInstant
              AND p.receivedAt < :toExclusive
              AND (:customerId IS NULL OR p.customerId = :customerId)
            """)
    BigDecimal sumVerifiedAmountReceivedBetween(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("fromInstant") Instant fromInstant,
            @Param("toExclusive") Instant toExclusive,
            @Param("customerId") UUID customerId);

    @Query(
            """
            SELECT COUNT(p) FROM PaymentTransactionEntity p
            WHERE p.tenantId = :tenantId
              AND p.status = :status
              AND p.receivedAt >= :fromInstant
              AND p.receivedAt < :toExclusive
              AND (:customerId IS NULL OR p.customerId = :customerId)
            """)
    long countVerifiedReceivedBetween(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("fromInstant") Instant fromInstant,
            @Param("toExclusive") Instant toExclusive,
            @Param("customerId") UUID customerId);

    @Query(
            """
            SELECT COALESCE(SUM(p.amount), 0) FROM PaymentTransactionEntity p
            WHERE p.tenantId = :tenantId
              AND p.status = :status
              AND p.receivedAt >= :fromInstant
              AND p.receivedAt < :toExclusive
              AND p.customerId IN :customerIds
            """)
    BigDecimal sumVerifiedAmountReceivedBetweenForCustomers(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("fromInstant") Instant fromInstant,
            @Param("toExclusive") Instant toExclusive,
            @Param("customerIds") Collection<UUID> customerIds);

    @Query(
            """
            SELECT COUNT(p) FROM PaymentTransactionEntity p
            WHERE p.tenantId = :tenantId
              AND p.status = :status
              AND p.receivedAt >= :fromInstant
              AND p.receivedAt < :toExclusive
              AND p.customerId IN :customerIds
            """)
    long countVerifiedReceivedBetweenForCustomers(
            @Param("tenantId") UUID tenantId,
            @Param("status") String status,
            @Param("fromInstant") Instant fromInstant,
            @Param("toExclusive") Instant toExclusive,
            @Param("customerIds") Collection<UUID> customerIds);

    @Query(
            """
            SELECT p FROM PaymentTransactionEntity p
            WHERE p.tenantId = :tenantId
              AND p.provider = :provider
              AND p.receivedAt >= :fromInstant
              AND p.receivedAt < :toExclusive
              AND p.status IN ('VERIFIED', 'PARTIALLY_REFUNDED', 'REFUNDED')
            ORDER BY p.receivedAt ASC
            """)
    List<PaymentTransactionEntity> findSettledByProviderReceivedBetween(
            @Param("tenantId") UUID tenantId,
            @Param("provider") String provider,
            @Param("fromInstant") Instant fromInstant,
            @Param("toExclusive") Instant toExclusive);
}
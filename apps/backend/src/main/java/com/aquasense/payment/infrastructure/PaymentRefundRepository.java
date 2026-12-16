package com.aquasense.payment.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRefundRepository extends JpaRepository<PaymentRefundEntity, UUID> {

    List<PaymentRefundEntity> findByTenantIdAndPaymentTransactionIdOrderByRefundedAtAsc(
            UUID tenantId, UUID paymentTransactionId);

    Optional<PaymentRefundEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    @Query(
            """
            SELECT COALESCE(SUM(r.amount), 0) FROM PaymentRefundEntity r
            WHERE r.tenantId = :tenantId AND r.paymentTransactionId = :paymentTransactionId
            """)
    BigDecimal sumRefundedAmount(
            @Param("tenantId") UUID tenantId, @Param("paymentTransactionId") UUID paymentTransactionId);
}
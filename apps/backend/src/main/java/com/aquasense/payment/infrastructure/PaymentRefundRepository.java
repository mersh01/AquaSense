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

    Optional<PaymentRefundEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    @Query(
            """
            SELECT COALESCE(SUM(r.amount), 0) FROM PaymentRefundEntity r
            WHERE r.tenantId = :tenantId
              AND r.paymentTransactionId = :paymentTransactionId
              AND r.status = :status
            """)
    BigDecimal sumRefundAmountByStatus(
            @Param("tenantId") UUID tenantId,
            @Param("paymentTransactionId") UUID paymentTransactionId,
            @Param("status") String status);

    default BigDecimal sumCompletedRefundedAmount(UUID tenantId, UUID paymentTransactionId) {
        return sumRefundAmountByStatus(tenantId, paymentTransactionId, PaymentRefundEntity.STATUS_COMPLETED);
    }

    default BigDecimal sumPendingRefundAmount(UUID tenantId, UUID paymentTransactionId) {
        return sumRefundAmountByStatus(tenantId, paymentTransactionId, PaymentRefundEntity.STATUS_PENDING);
    }
}
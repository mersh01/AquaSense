package com.aquasense.payment.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface PaymentRefundAllocationRepository extends JpaRepository<PaymentRefundAllocationEntity, UUID> {

    List<PaymentRefundAllocationEntity> findByTenantIdAndPaymentRefundIdOrderByCreatedAtAsc(
            UUID tenantId, UUID paymentRefundId);

    @Query(
            """
            SELECT COALESCE(SUM(ra.reversedAmount), 0)
            FROM PaymentRefundAllocationEntity ra
            JOIN PaymentRefundEntity r ON r.id = ra.paymentRefundId AND r.tenantId = ra.tenantId
            WHERE ra.tenantId = :tenantId
              AND r.paymentTransactionId = :paymentTransactionId
              AND ra.invoiceId = :invoiceId
              AND r.status = :status
            """)
    BigDecimal sumReversedForPaymentInvoiceByRefundStatus(
            @Param("tenantId") UUID tenantId,
            @Param("paymentTransactionId") UUID paymentTransactionId,
            @Param("invoiceId") UUID invoiceId,
            @Param("status") String status);

    @Query(
            """
            SELECT COALESCE(SUM(ra.reversedAmount), 0)
            FROM PaymentRefundAllocationEntity ra
            JOIN PaymentRefundEntity r ON r.id = ra.paymentRefundId AND r.tenantId = ra.tenantId
            WHERE ra.tenantId = :tenantId
              AND r.paymentTransactionId = :paymentTransactionId
              AND r.status = :status
            """)
    BigDecimal sumReversedForPaymentByRefundStatus(
            @Param("tenantId") UUID tenantId,
            @Param("paymentTransactionId") UUID paymentTransactionId,
            @Param("status") String status);

    default BigDecimal sumCompletedReversedForPaymentInvoice(
            UUID tenantId, UUID paymentTransactionId, UUID invoiceId) {
        return sumReversedForPaymentInvoiceByRefundStatus(
                tenantId, paymentTransactionId, invoiceId, PaymentRefundEntity.STATUS_COMPLETED);
    }

    default BigDecimal sumPendingReversedForPaymentInvoice(
            UUID tenantId, UUID paymentTransactionId, UUID invoiceId) {
        return sumReversedForPaymentInvoiceByRefundStatus(
                tenantId, paymentTransactionId, invoiceId, PaymentRefundEntity.STATUS_PENDING);
    }

    default BigDecimal sumCompletedReversedForPayment(UUID tenantId, UUID paymentTransactionId) {
        return sumReversedForPaymentByRefundStatus(
                tenantId, paymentTransactionId, PaymentRefundEntity.STATUS_COMPLETED);
    }

    default BigDecimal sumPendingReversedForPayment(UUID tenantId, UUID paymentTransactionId) {
        return sumReversedForPaymentByRefundStatus(
                tenantId, paymentTransactionId, PaymentRefundEntity.STATUS_PENDING);
    }
}
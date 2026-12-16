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
            """)
    BigDecimal sumReversedForPaymentInvoice(
            @Param("tenantId") UUID tenantId,
            @Param("paymentTransactionId") UUID paymentTransactionId,
            @Param("invoiceId") UUID invoiceId);

    @Query(
            """
            SELECT COALESCE(SUM(ra.reversedAmount), 0)
            FROM PaymentRefundAllocationEntity ra
            JOIN PaymentRefundEntity r ON r.id = ra.paymentRefundId AND r.tenantId = ra.tenantId
            WHERE ra.tenantId = :tenantId AND r.paymentTransactionId = :paymentTransactionId
            """)
    BigDecimal sumReversedForPayment(
            @Param("tenantId") UUID tenantId, @Param("paymentTransactionId") UUID paymentTransactionId);
}
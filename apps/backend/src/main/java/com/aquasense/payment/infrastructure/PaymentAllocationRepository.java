package com.aquasense.payment.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocationEntity, UUID> {

    List<PaymentAllocationEntity> findByTenantIdAndPaymentTransactionIdOrderByCreatedAtAsc(
            UUID tenantId, UUID paymentTransactionId);

    @Query(
            """
            SELECT COALESCE(SUM(a.allocatedAmount), 0)
            FROM PaymentAllocationEntity a
            WHERE a.tenantId = :tenantId AND a.paymentTransactionId = :paymentTransactionId
            """)
    BigDecimal sumAllocatedAmountByPayment(
            @Param("tenantId") UUID tenantId, @Param("paymentTransactionId") UUID paymentTransactionId);
}
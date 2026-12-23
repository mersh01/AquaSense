package com.aquasense.billing.api;

import java.math.BigDecimal;
import java.util.UUID;

public interface BillingInvoicePaymentApi {

    InvoicePaymentView requireAllocatableInvoice(UUID tenantId, UUID invoiceId);

    void applyPaymentAllocation(
            UUID tenantId, UUID invoiceId, UUID customerId, String currencyCode, BigDecimal allocatedAmount);

    void reversePaymentAllocation(UUID tenantId, UUID invoiceId, BigDecimal reversedAmount);

    record InvoicePaymentView(
            UUID invoiceId,
            UUID customerId,
            String currencyCode,
            String status,
            BigDecimal balanceDue) {}
}
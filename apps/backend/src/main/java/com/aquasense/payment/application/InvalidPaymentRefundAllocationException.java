package com.aquasense.payment.application;

import java.util.UUID;

public class InvalidPaymentRefundAllocationException extends RuntimeException {

    public InvalidPaymentRefundAllocationException(String message) {
        super(message);
    }

    public static InvalidPaymentRefundAllocationException invoiceNotAllocated(UUID invoiceId) {
        return new InvalidPaymentRefundAllocationException("Invoice was not allocated on this payment: " + invoiceId);
    }

    public static InvalidPaymentRefundAllocationException reversalExceedsAllocation(UUID invoiceId) {
        return new InvalidPaymentRefundAllocationException(
                "Reversal exceeds remaining allocated amount for invoice: " + invoiceId);
    }
}
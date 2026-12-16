package com.aquasense.payment.application;

import java.util.UUID;

public class PaymentRefundNotPendingException extends RuntimeException {

    public PaymentRefundNotPendingException(UUID refundId) {
        super("Payment refund is not pending approval: " + refundId);
    }
}
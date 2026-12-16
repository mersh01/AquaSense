package com.aquasense.payment.application;

import java.util.UUID;

public class UnknownPaymentRefundException extends RuntimeException {

    public UnknownPaymentRefundException(UUID refundId) {
        super("Payment refund not found: " + refundId);
    }
}
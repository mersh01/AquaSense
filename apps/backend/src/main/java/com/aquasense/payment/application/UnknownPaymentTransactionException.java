package com.aquasense.payment.application;

import java.util.UUID;

public class UnknownPaymentTransactionException extends RuntimeException {

    public UnknownPaymentTransactionException(UUID paymentId) {
        super("Payment transaction not found: " + paymentId);
    }
}
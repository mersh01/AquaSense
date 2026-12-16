package com.aquasense.payment.application;

import java.util.UUID;

public class PaymentNotReconcilableException extends RuntimeException {

    public PaymentNotReconcilableException(UUID paymentId) {
        super("Payment is not reconcilable: " + paymentId);
    }
}
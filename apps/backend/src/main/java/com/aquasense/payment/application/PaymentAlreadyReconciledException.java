package com.aquasense.payment.application;

import java.util.UUID;

public class PaymentAlreadyReconciledException extends RuntimeException {

    public PaymentAlreadyReconciledException(UUID paymentId) {
        super("Payment is already reconciled: " + paymentId);
    }
}
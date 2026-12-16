package com.aquasense.payment.application;

import java.util.UUID;

public class PaymentNotRefundableException extends RuntimeException {

    public PaymentNotRefundableException(UUID paymentId) {
        super("Payment is not refundable: " + paymentId);
    }
}
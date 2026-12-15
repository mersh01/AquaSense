package com.aquasense.payment.application;

import java.math.BigDecimal;
import java.util.UUID;

public class PaymentUnappliedBalanceException extends RuntimeException {

    public PaymentUnappliedBalanceException(UUID paymentId, BigDecimal unappliedAmount) {
        super("Insufficient unapplied balance on payment " + paymentId + ": " + unappliedAmount);
    }
}
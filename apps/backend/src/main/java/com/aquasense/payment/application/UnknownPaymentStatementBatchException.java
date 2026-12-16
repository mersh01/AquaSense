package com.aquasense.payment.application;

import java.util.UUID;

public class UnknownPaymentStatementBatchException extends RuntimeException {

    public UnknownPaymentStatementBatchException(UUID batchId) {
        super("Payment statement batch not found: " + batchId);
    }
}
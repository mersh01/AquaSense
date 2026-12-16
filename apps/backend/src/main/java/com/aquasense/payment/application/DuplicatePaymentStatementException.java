package com.aquasense.payment.application;

public class DuplicatePaymentStatementException extends RuntimeException {

    public DuplicatePaymentStatementException(String provider, String statementReference) {
        super("Payment statement already imported: " + provider + " / " + statementReference);
    }
}
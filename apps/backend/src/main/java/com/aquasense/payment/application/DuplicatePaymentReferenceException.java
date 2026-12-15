package com.aquasense.payment.application;

public class DuplicatePaymentReferenceException extends RuntimeException {

    public DuplicatePaymentReferenceException(String providerReference) {
        super("Payment reference already recorded: " + providerReference);
    }
}
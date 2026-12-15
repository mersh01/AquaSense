package com.aquasense.payment.application;

import java.math.BigDecimal;

public class InvalidPaymentAllocationException extends RuntimeException {

    public InvalidPaymentAllocationException(String message) {
        super(message);
    }

    public static InvalidPaymentAllocationException allocationSumExceedsPayment(
            BigDecimal paymentAmount, BigDecimal allocationTotal) {
        return new InvalidPaymentAllocationException(
                "Allocation total " + allocationTotal + " exceeds payment amount " + paymentAmount);
    }

    public static InvalidPaymentAllocationException customerMismatch() {
        return new InvalidPaymentAllocationException("Invoice customer does not match payment customer");
    }

    public static InvalidPaymentAllocationException currencyMismatch() {
        return new InvalidPaymentAllocationException("Invoice currency does not match payment currency");
    }
}
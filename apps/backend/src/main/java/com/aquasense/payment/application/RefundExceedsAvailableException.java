package com.aquasense.payment.application;

import java.math.BigDecimal;

public class RefundExceedsAvailableException extends RuntimeException {

    public RefundExceedsAvailableException(BigDecimal requested, BigDecimal available) {
        super("Refund amount " + requested + " exceeds refundable balance " + available);
    }
}
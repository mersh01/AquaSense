package com.aquasense.payment.application;

public class PaymentRefundSelfApprovalException extends RuntimeException {

    public PaymentRefundSelfApprovalException() {
        super("The approver cannot be the same user who requested the refund");
    }
}
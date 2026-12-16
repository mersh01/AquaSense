package com.aquasense.payment.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.UNAUTHORIZED)
public class InvalidPaymentCallbackSignatureException extends RuntimeException {

    public InvalidPaymentCallbackSignatureException() {
        super("Invalid payment callback signature");
    }
}
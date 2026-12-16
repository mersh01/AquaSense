package com.aquasense.payment.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class PaymentSandboxCallbackDisabledException extends RuntimeException {

    public PaymentSandboxCallbackDisabledException() {
        super("Sandbox payment callbacks are not enabled for this tenant");
    }
}
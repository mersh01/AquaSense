package com.aquasense.telemetry.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidTelemetryException extends RuntimeException {

    private final String failureCode;

    public InvalidTelemetryException(String failureCode, String detail) {
        super(detail);
        this.failureCode = failureCode;
    }

    public String failureCode() {
        return failureCode;
    }

    public String failureDetail() {
        return getMessage();
    }
}
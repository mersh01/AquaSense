package com.aquasense.billing.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class UnknownBillingDeviceException extends RuntimeException {

    public UnknownBillingDeviceException(UUID deviceId) {
        super("Device not found: " + deviceId);
    }
}
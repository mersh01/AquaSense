package com.aquasense.device.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class UnknownServiceConnectionException extends RuntimeException {
    public UnknownServiceConnectionException(UUID serviceConnectionId) {
        super("Service connection not found for tenant: " + serviceConnectionId);
    }
}
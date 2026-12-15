package com.aquasense.device.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class NoActiveMeterOnConnectionException extends RuntimeException {
    public NoActiveMeterOnConnectionException(UUID serviceConnectionId) {
        super("No active meter installation for service connection: " + serviceConnectionId);
    }
}
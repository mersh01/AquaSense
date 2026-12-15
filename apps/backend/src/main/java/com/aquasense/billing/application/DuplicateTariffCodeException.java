package com.aquasense.billing.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class DuplicateTariffCodeException extends RuntimeException {

    public DuplicateTariffCodeException(String code) {
        super("Tariff code already exists: " + code);
    }
}
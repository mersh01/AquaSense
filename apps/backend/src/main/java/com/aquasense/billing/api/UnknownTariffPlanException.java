package com.aquasense.billing.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class UnknownTariffPlanException extends RuntimeException {

    public UnknownTariffPlanException(UUID tariffPlanId) {
        super("Tariff plan not found: " + tariffPlanId);
    }
}
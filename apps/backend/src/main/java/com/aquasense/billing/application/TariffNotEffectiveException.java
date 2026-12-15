package com.aquasense.billing.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public class TariffNotEffectiveException extends RuntimeException {

    public TariffNotEffectiveException(UUID tariffPlanId) {
        super("Tariff plan is not effective for the billing period window: " + tariffPlanId);
    }
}
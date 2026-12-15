package com.aquasense.identity.application;

public class InactiveUserException extends RuntimeException {

    public InactiveUserException(String identityProviderId) {
        super("User account is not active: " + identityProviderId);
    }
}
package com.aquasense.identity.application;

public class DuplicateIdentityProviderIdException extends RuntimeException {

    public DuplicateIdentityProviderIdException(String identityProviderId) {
        super("Identity provider subject already registered: " + identityProviderId);
    }
}
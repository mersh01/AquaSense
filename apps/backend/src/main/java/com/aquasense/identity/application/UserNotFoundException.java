package com.aquasense.identity.application;

public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException(String identityProviderId) {
        super("User not found for identity provider subject: " + identityProviderId);
    }
}
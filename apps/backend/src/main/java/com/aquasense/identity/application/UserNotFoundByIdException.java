package com.aquasense.identity.application;

import java.util.UUID;

public class UserNotFoundByIdException extends RuntimeException {

    public UserNotFoundByIdException(UUID userId) {
        super("User not found: " + userId);
    }
}
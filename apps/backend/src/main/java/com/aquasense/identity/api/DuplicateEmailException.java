package com.aquasense.identity.api;

public class DuplicateEmailException extends RuntimeException {
    public DuplicateEmailException() {
        super("Email already registered");
    }
}

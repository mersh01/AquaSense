package com.aquasense.identity.application;

public class DuplicatePhoneException extends RuntimeException {
    public DuplicatePhoneException(String phoneE164) {
        super("Phone already registered");
    }
}
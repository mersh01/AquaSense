package com.aquasense.shared.phone;

public class InvalidPhoneException extends RuntimeException {
    public InvalidPhoneException() {
        super("Invalid phone number");
    }
}
package com.aquasense.customer.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
class CustomerNotFoundException extends RuntimeException {
    CustomerNotFoundException(UUID id) {
        super("Customer not found: " + id);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateCustomerNumberException extends RuntimeException {
    DuplicateCustomerNumberException(String customerNumber) {
        super("Customer number already exists: " + customerNumber);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidCustomerStatusException extends RuntimeException {
    InvalidCustomerStatusException(String status) {
        super("Invalid customer status: " + status);
    }
}
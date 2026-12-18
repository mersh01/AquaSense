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

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateAccountNumberException extends RuntimeException {
    DuplicateAccountNumberException(String accountNumber) {
        super("Account number already exists: " + accountNumber);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class CustomerAccountNotFoundException extends RuntimeException {
    CustomerAccountNotFoundException(UUID id) {
        super("Customer account not found: " + id);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class CustomerAccountMismatchException extends RuntimeException {
    CustomerAccountMismatchException(UUID accountId, UUID customerId) {
        super("Account " + accountId + " does not belong to customer " + customerId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class ServiceConnectionNotFoundException extends RuntimeException {
    ServiceConnectionNotFoundException(UUID id) {
        super("Service connection not found: " + id);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateConnectionNumberException extends RuntimeException {
    DuplicateConnectionNumberException(String connectionNumber) {
        super("Connection number already exists: " + connectionNumber);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidOrganizationUnitException extends RuntimeException {
    InvalidOrganizationUnitException(UUID organizationUnitId) {
        super("Organization unit not found in tenant: " + organizationUnitId);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidConnectionStatusTransitionException extends RuntimeException {
    InvalidConnectionStatusTransitionException(String fromStatus, String toStatus) {
        super("Invalid connection status transition: " + fromStatus + " -> " + toStatus);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateCustomerUserLinkException extends RuntimeException {
    DuplicateCustomerUserLinkException(UUID userId) {
        super("User already linked to a customer in tenant: " + userId);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class PendingConnectionStatusChangeExistsException extends RuntimeException {
    PendingConnectionStatusChangeExistsException(UUID connectionId) {
        super("A pending status change request already exists for connection: " + connectionId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class ServiceConnectionStatusChangeRequestNotFoundException extends RuntimeException {
    ServiceConnectionStatusChangeRequestNotFoundException(UUID requestId) {
        super("Service connection status change request not found: " + requestId);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class ConnectionStatusChangeRequestNotPendingException extends RuntimeException {
    ConnectionStatusChangeRequestNotPendingException(UUID requestId) {
        super("Status change request is not pending: " + requestId);
    }
}

@ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
class ConnectionStatusChangeSelfApprovalException extends RuntimeException {
    ConnectionStatusChangeSelfApprovalException() {
        super("Maker cannot approve their own connection status change request");
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class ConnectionStatusChangedSinceRequestException extends RuntimeException {
    ConnectionStatusChangedSinceRequestException(String expected, String actual) {
        super("Connection status changed since request was created: expected " + expected + " but was " + actual);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class CustomerUserLinkNotFoundException extends RuntimeException {
    CustomerUserLinkNotFoundException(UUID userId) {
        super("Customer user link not found for user: " + userId);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidAccountOwnershipTransferException extends RuntimeException {
    InvalidAccountOwnershipTransferException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidServiceConnectionAssignmentException extends RuntimeException {
    InvalidServiceConnectionAssignmentException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class ServiceBoundaryNotFoundForAssignmentException extends RuntimeException {
    ServiceBoundaryNotFoundForAssignmentException(UUID serviceBoundaryId) {
        super("Service boundary not found: " + serviceBoundaryId);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidServiceConnectionLocationException extends RuntimeException {
    InvalidServiceConnectionLocationException(String message) {
        super(message);
    }
}
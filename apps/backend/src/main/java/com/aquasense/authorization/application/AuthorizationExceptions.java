package com.aquasense.authorization.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.CONFLICT)
class DuplicateRoleCodeException extends RuntimeException {
    DuplicateRoleCodeException(UUID tenantId, String code) {
        super("Role code already exists for tenant: " + code);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class RoleNotFoundException extends RuntimeException {
    RoleNotFoundException(UUID roleId) {
        super("Role not found: " + roleId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class RoleAssignmentNotFoundException extends RuntimeException {
    RoleAssignmentNotFoundException(UUID assignmentId) {
        super("Role assignment not found: " + assignmentId);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class UnknownPermissionCodeException extends RuntimeException {
    UnknownPermissionCodeException() {
        super("One or more permission codes are not defined in the catalog");
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class PermissionNotAllowedForTenantRoleException extends RuntimeException {
    PermissionNotAllowedForTenantRoleException(String code) {
        super("Permission cannot be granted to tenant roles: " + code);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class RoleAssignmentAlreadyExistsException extends RuntimeException {
    RoleAssignmentAlreadyExistsException(UUID tenantId, UUID userId, UUID roleId) {
        super("Role assignment already exists for user " + userId + " and role " + roleId);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidRoleAccessScopeException extends RuntimeException {
    InvalidRoleAccessScopeException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class RoleNotFoundByCodeException extends RuntimeException {
    RoleNotFoundByCodeException(String code) {
        super("Role not found: " + code);
    }
}

@ResponseStatus(HttpStatus.FORBIDDEN)
class InsufficientDelegationScopeException extends RuntimeException {
    InsufficientDelegationScopeException() {
        super("Cannot grant permissions or roles beyond your authorized scope");
    }
}
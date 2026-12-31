package com.aquasense.maintenance.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
class MaintenanceRequestNotFoundException extends RuntimeException {
    MaintenanceRequestNotFoundException(UUID requestId) {
        super("Maintenance request not found: " + requestId);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class WorkOrderNotFoundException extends RuntimeException {
    WorkOrderNotFoundException(UUID workOrderId) {
        super("Work order not found: " + workOrderId);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class FieldActionConflictException extends RuntimeException {
    FieldActionConflictException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidFieldActionException extends RuntimeException {
    InvalidFieldActionException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidMaintenanceIssueTypeException extends RuntimeException {
    InvalidMaintenanceIssueTypeException(String issueType) {
        super("Invalid maintenance issue type: " + issueType);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class MaintenanceTargetRequiredException extends RuntimeException {
    MaintenanceTargetRequiredException() {
        super("Maintenance request requires a device or service connection");
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class UnknownMaintenanceTargetException extends RuntimeException {
    UnknownMaintenanceTargetException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidWorkOrderStatusTransitionException extends RuntimeException {
    InvalidWorkOrderStatusTransitionException(String from, String to) {
        super("Invalid work order status transition: " + from + " -> " + to);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidOrganizationUnitException extends RuntimeException {
    InvalidOrganizationUnitException(UUID organizationUnitId) {
        super("Organization unit not found in tenant: " + organizationUnitId);
    }
}

@ResponseStatus(HttpStatus.FORBIDDEN)
class UnauthorizedTechnicianAssignmentException extends RuntimeException {
    UnauthorizedTechnicianAssignmentException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class EmptyWorkOrderEvidenceException extends RuntimeException {
    EmptyWorkOrderEvidenceException() {
        super("Work order evidence requires inspection notes, installation details, photos, or parts used");
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidWorkOrderEvidenceException extends RuntimeException {
    InvalidWorkOrderEvidenceException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class PreventiveMaintenanceScheduleNotFoundException extends RuntimeException {
    PreventiveMaintenanceScheduleNotFoundException(UUID scheduleId) {
        super("Preventive maintenance schedule not found: " + scheduleId);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class PreventiveMaintenanceDueAlreadyGeneratedException extends RuntimeException {
    PreventiveMaintenanceDueAlreadyGeneratedException(UUID scheduleId) {
        super("A work order is already open for this due preventive task: " + scheduleId);
    }
}

@ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
class PreventiveMaintenanceNotYetDueException extends RuntimeException {
    PreventiveMaintenanceNotYetDueException(UUID scheduleId) {
        super("Preventive maintenance schedule is not yet due: " + scheduleId);
    }
}
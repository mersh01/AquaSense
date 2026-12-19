package com.aquasense.helpdesk.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

@ResponseStatus(HttpStatus.NOT_FOUND)
class SupportTicketNotFoundException extends RuntimeException {
    SupportTicketNotFoundException(UUID ticketId) {
        super("Support ticket not found: " + ticketId);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidSupportTicketTargetException extends RuntimeException {
    InvalidSupportTicketTargetException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.FORBIDDEN)
class SupportTicketAccessDeniedException extends RuntimeException {
    SupportTicketAccessDeniedException() {
        super("Not authorized to access this support ticket");
    }
}

@ResponseStatus(HttpStatus.FORBIDDEN)
class UnauthorizedSupportTicketAssignmentException extends RuntimeException {
    UnauthorizedSupportTicketAssignmentException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidSupportTicketStatusTransitionException extends RuntimeException {
    InvalidSupportTicketStatusTransitionException(String from, String to) {
        super("Invalid support ticket status transition: " + from + " -> " + to);
    }
}

@ResponseStatus(HttpStatus.FORBIDDEN)
class CustomerPortalNotLinkedException extends RuntimeException {
    CustomerPortalNotLinkedException() {
        super("No active customer profile linked to this user");
    }
}

@ResponseStatus(HttpStatus.BAD_REQUEST)
class InvalidSupportTicketPriorityEscalationException extends RuntimeException {
    InvalidSupportTicketPriorityEscalationException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.CONFLICT)
class TicketMessageConflictException extends RuntimeException {
    TicketMessageConflictException(String message) {
        super(message);
    }
}

@ResponseStatus(HttpStatus.NOT_FOUND)
class TicketPhotoNotFoundException extends RuntimeException {
    TicketPhotoNotFoundException() {
        super("Ticket photo not found");
    }
}
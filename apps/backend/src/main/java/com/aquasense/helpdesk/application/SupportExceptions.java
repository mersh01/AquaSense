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
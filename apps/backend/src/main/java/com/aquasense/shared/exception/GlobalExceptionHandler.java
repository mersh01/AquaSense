package com.aquasense.shared.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError)
                .collect(Collectors.joining("; "));
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put(
                "fields",
                ex.getBindingResult().getFieldErrors().stream().map(FieldError::getField).toList());
        return ApiProblems.entity(
                HttpStatus.BAD_REQUEST, "validation.error", "VALIDATION_ERROR", detail, parameters, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.BAD_REQUEST, "validation.error", "VALIDATION_ERROR", ex.getMessage(), Map.of(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return ApiProblems.entity(
                HttpStatus.FORBIDDEN, "access.denied", "ACCESS_DENIED", ex.getMessage(), Map.of(), request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        ResponseStatus responseStatus = AnnotatedElementUtils.findMergedAnnotation(ex.getClass(), ResponseStatus.class);
        if (responseStatus != null) {
            HttpStatus status = responseStatus.code();
            String detail = ex.getMessage() != null ? ex.getMessage() : status.getReasonPhrase();
            return ApiProblems.entity(status, "domain.error", "DOMAIN_ERROR", detail, Map.of(), request);
        }
        return ApiProblems.entity(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "internal.error",
                "INTERNAL_SERVER_ERROR",
                "An unexpected error occurred.",
                Map.of(),
                request);
    }

    private String formatFieldError(FieldError error) {
        return error.getField() + ": " + error.getDefaultMessage();
    }
}

package com.aquasense.platform.api;

import com.aquasense.platform.application.DuplicateTenantCodeException;
import com.aquasense.platform.application.TenantNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(basePackageClasses = {PlatformTenantController.class, TenantSettingsController.class})
public class PlatformApiExceptionHandler {

    @ExceptionHandler(DuplicateTenantCodeException.class)
    ResponseEntity<ProblemDetail> handleDuplicateTenant(DuplicateTenantCodeException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "tenant.duplicate-code", ex.getMessage(), request);
    }

    @ExceptionHandler(TenantNotFoundException.class)
    ResponseEntity<ProblemDetail> handleTenantNotFound(TenantNotFoundException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "tenant.not-found", ex.getMessage(), request);
    }

    private ResponseEntity<ProblemDetail> problem(
            HttpStatus status, String typeSuffix, String detail, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/" + typeSuffix));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(status).body(problem);
    }
}
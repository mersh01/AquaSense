package com.aquasense.platform.api;

import com.aquasense.platform.application.DuplicateTenantCodeException;
import com.aquasense.platform.application.InvalidTenantLifecycleRequestException;
import com.aquasense.platform.application.PendingTenantLifecycleRequestException;
import com.aquasense.platform.application.PlatformTenantLifecycleSelfApprovalException;
import com.aquasense.platform.application.TenantNotFoundException;
import com.aquasense.platform.api.TenantQuotaExceededException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(
        basePackageClasses = {
            PlatformTenantController.class,
            PlatformTenantLifecycleController.class,
            TenantSettingsController.class,
            TenantWorkloadController.class
        })
public class PlatformApiExceptionHandler {

    @ExceptionHandler(TenantQuotaExceededException.class)
    ResponseEntity<ProblemDetail> handleQuotaExceeded(TenantQuotaExceededException ex, HttpServletRequest request) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "tenant.quota.exceeded", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateTenantCodeException.class)
    ResponseEntity<ProblemDetail> handleDuplicateTenant(DuplicateTenantCodeException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "tenant.duplicate-code", ex.getMessage(), request);
    }

    @ExceptionHandler(TenantNotFoundException.class)
    ResponseEntity<ProblemDetail> handleTenantNotFound(TenantNotFoundException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "tenant.not-found", ex.getMessage(), request);
    }

    @ExceptionHandler(PendingTenantLifecycleRequestException.class)
    ResponseEntity<ProblemDetail> handlePendingLifecycle(
            PendingTenantLifecycleRequestException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "tenant.lifecycle.pending", ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidTenantLifecycleRequestException.class)
    ResponseEntity<ProblemDetail> handleInvalidLifecycle(
            InvalidTenantLifecycleRequestException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "tenant.lifecycle.invalid", ex.getMessage(), request);
    }

    @ExceptionHandler(PlatformTenantLifecycleSelfApprovalException.class)
    ResponseEntity<ProblemDetail> handleSelfApproval(
            PlatformTenantLifecycleSelfApprovalException ex, HttpServletRequest request) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "tenant.lifecycle.self-approval", ex.getMessage(), request);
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
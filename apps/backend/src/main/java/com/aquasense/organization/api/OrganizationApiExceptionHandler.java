package com.aquasense.organization.api;

import com.aquasense.organization.application.OrganizationDomainException;
import com.aquasense.shared.exception.ApiProblems;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = {
        OrganizationLevelController.class,
        OrganizationUnitController.class
})
public class OrganizationApiExceptionHandler {

    @ExceptionHandler(OrganizationDomainException.class)
    ResponseEntity<ProblemDetail> handleOrganizationDomain(RuntimeException ex, HttpServletRequest request) {
        return ApiProblems.entity(HttpStatus.BAD_REQUEST, "organization.invalid", ex.getMessage(), request);
    }
}

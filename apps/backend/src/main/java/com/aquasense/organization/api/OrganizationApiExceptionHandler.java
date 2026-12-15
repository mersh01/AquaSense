package com.aquasense.organization.api;

import com.aquasense.organization.application.OrganizationDomainException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(basePackageClasses = {
        OrganizationLevelController.class,
        OrganizationUnitController.class
})
public class OrganizationApiExceptionHandler {

    @ExceptionHandler(OrganizationDomainException.class)
    ResponseEntity<ProblemDetail> handleOrganizationDomain(RuntimeException ex, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setType(URI.create("https://api.aquasense.local/problems/organization.invalid"));
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
    }
}
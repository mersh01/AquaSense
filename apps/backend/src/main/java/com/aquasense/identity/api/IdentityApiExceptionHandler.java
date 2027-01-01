package com.aquasense.identity.api;

import com.aquasense.identity.application.DuplicateIdentityProviderIdException;
import com.aquasense.identity.application.InactiveUserException;
import com.aquasense.identity.application.MembershipAlreadyExistsException;
import com.aquasense.identity.application.UserNotFoundByIdException;
import com.aquasense.identity.application.UserNotFoundException;
import com.aquasense.shared.exception.ApiProblems;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = {UserProfileController.class, PlatformTenantMembershipController.class})
public class IdentityApiExceptionHandler {

    @ExceptionHandler({
        UserNotFoundException.class,
        UserNotFoundByIdException.class
    })
    ResponseEntity<ProblemDetail> handleUserNotFound(RuntimeException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "identity.user-not-found", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateIdentityProviderIdException.class)
    ResponseEntity<ProblemDetail> handleDuplicateIdentity(
            DuplicateIdentityProviderIdException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "identity.duplicate-subject", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ResponseEntity<ProblemDetail> handleDuplicateEmail(
            DuplicateEmailException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "identity.duplicate-email", ex.getMessage(), request);
    }

    @ExceptionHandler(MembershipAlreadyExistsException.class)
    ResponseEntity<ProblemDetail> handleDuplicateMembership(
            MembershipAlreadyExistsException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "identity.membership-exists", ex.getMessage(), request);
    }

    @ExceptionHandler({InactiveUserException.class, IllegalArgumentException.class})
    ResponseEntity<ProblemDetail> handleBadRequest(RuntimeException ex, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "identity.invalid-request", ex.getMessage(), request);
    }

    private ResponseEntity<ProblemDetail> problem(
            HttpStatus status, String typeSuffix, String detail, HttpServletRequest request) {
        return ApiProblems.entity(status, typeSuffix, detail, request);
    }
}
package com.aquasense.onboarding.api;

import com.aquasense.identity.api.DuplicateEmailException;
import com.aquasense.onboarding.application.ConnectionRegistrationReviewService;
import com.aquasense.onboarding.application.StaffInvitationService;
import com.aquasense.onboarding.domain.OnboardingRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = {
        PublicOnboardingController.class,
        StaffInvitationController.class,
        ConnectionRegistrationReviewController.class,
        PlatformPersonProvisioningController.class
})
public class OnboardingApiExceptionHandler {

    @ExceptionHandler(OnboardingRejectedException.class)
    ProblemDetail rejected() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request could not be completed");
    }

    @ExceptionHandler(StaffInvitationService.StaffInvitationForbiddenException.class)
    ProblemDetail forbidden() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Forbidden");
    }

    @ExceptionHandler(StaffInvitationService.StaffInvitationNotFoundException.class)
    ProblemDetail notFound() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Not found");
    }

    @ExceptionHandler(StaffInvitationService.StaffInvitationConflictException.class)
    ProblemDetail conflict() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "A pending invitation already exists for this phone");
    }

    @ExceptionHandler(StaffInvitationService.StaffInvitationValidationException.class)
    ProblemDetail validation(StaffInvitationService.StaffInvitationValidationException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(ConnectionRegistrationReviewService.ConnectionRegistrationNotFoundException.class)
    ProblemDetail applicationNotFound() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Not found");
    }

    @ExceptionHandler(ConnectionRegistrationReviewService.ConnectionRegistrationConflictException.class)
    ProblemDetail applicationConflict() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Application is no longer pending");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid(IllegalArgumentException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ProblemDetail duplicateEmail() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Email already registered");
    }
}
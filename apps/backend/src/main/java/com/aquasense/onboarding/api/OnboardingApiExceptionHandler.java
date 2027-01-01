package com.aquasense.onboarding.api;

import com.aquasense.identity.api.DuplicateEmailException;
import com.aquasense.onboarding.application.ConnectionRegistrationReviewService;
import com.aquasense.onboarding.application.StaffInvitationService;
import com.aquasense.onboarding.domain.OnboardingRejectedException;
import com.aquasense.shared.exception.ApiProblems;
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
        return problem(HttpStatus.BAD_REQUEST, "ONBOARDING_REJECTED", "Request could not be completed");
    }

    @ExceptionHandler(StaffInvitationService.StaffInvitationForbiddenException.class)
    ProblemDetail forbidden() {
        return problem(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Forbidden");
    }

    @ExceptionHandler(StaffInvitationService.StaffInvitationNotFoundException.class)
    ProblemDetail notFound() {
        return problem(HttpStatus.NOT_FOUND, "STAFF_INVITATION_NOT_FOUND", "Not found");
    }

    @ExceptionHandler(StaffInvitationService.StaffInvitationConflictException.class)
    ProblemDetail conflict() {
        return problem(
                HttpStatus.CONFLICT,
                "STAFF_INVITATION_CONFLICT",
                "A pending invitation already exists for this phone");
    }

    @ExceptionHandler(StaffInvitationService.StaffInvitationValidationException.class)
    ProblemDetail validation(StaffInvitationService.StaffInvitationValidationException ex) {
        return problem(HttpStatus.BAD_REQUEST, "STAFF_INVITATION_INVALID", ex.getMessage());
    }

    @ExceptionHandler(ConnectionRegistrationReviewService.ConnectionRegistrationNotFoundException.class)
    ProblemDetail applicationNotFound() {
        return problem(HttpStatus.NOT_FOUND, "CONNECTION_REGISTRATION_NOT_FOUND", "Not found");
    }

    @ExceptionHandler(ConnectionRegistrationReviewService.ConnectionRegistrationConflictException.class)
    ProblemDetail applicationConflict() {
        return problem(HttpStatus.CONFLICT, "CONNECTION_REGISTRATION_CONFLICT", "Application is no longer pending");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, "ONBOARDING_INVALID", ex.getMessage());
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ProblemDetail duplicateEmail() {
        return problem(HttpStatus.CONFLICT, "DUPLICATE_EMAIL", "Email already registered");
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        return ApiProblems.enrich(ProblemDetail.forStatusAndDetail(status, detail), code, java.util.Map.of());
    }
}

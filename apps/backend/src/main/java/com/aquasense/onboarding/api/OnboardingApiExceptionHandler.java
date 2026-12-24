package com.aquasense.onboarding.api;

import com.aquasense.onboarding.domain.OnboardingRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = PublicOnboardingController.class)
public class OnboardingApiExceptionHandler {

    @ExceptionHandler(OnboardingRejectedException.class)
    ProblemDetail rejected() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request could not be completed");
    }
}
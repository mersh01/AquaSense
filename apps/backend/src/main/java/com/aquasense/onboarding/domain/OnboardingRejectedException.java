package com.aquasense.onboarding.domain;

/** Generic failure for public onboarding (anti-enumeration). */
public class OnboardingRejectedException extends RuntimeException {
    public OnboardingRejectedException() {
        super("Request could not be completed");
    }
}
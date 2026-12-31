package com.aquasense.onboarding.api;

import com.aquasense.onboarding.application.CustomerRegistrationService;
import com.aquasense.onboarding.application.OtpChallengeService;
import com.aquasense.onboarding.application.StaffInvitationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/public/onboarding")
public class PublicOnboardingController {

    private final CustomerRegistrationService registration;
    private final StaffInvitationService staffInvitations;

    public PublicOnboardingController(
            CustomerRegistrationService registration, StaffInvitationService staffInvitations) {
        this.registration = registration;
        this.staffInvitations = staffInvitations;
    }

    @GetMapping("/utilities")
    List<CustomerRegistrationService.PublicUtilityView> utilities() {
        return registration.listUtilities();
    }

    @PostMapping("/customer/register/start")
    ChallengeResponse startRegister(@RequestBody RegisterStartRequest body, HttpServletRequest request) {
        var issued = registration.startRegistration(body.tenantId(), body.phone(), clientKey(request));
        return new ChallengeResponse(issued.challengeId());
    }

    @PostMapping("/customer/register/verify-phone")
    ContinuationResponse verifyRegisterPhone(@RequestBody VerifyRequest body) {
        String continuation = registration.verifyRegistrationPhone(body.challengeId(), body.phone(), body.code());
        return new ContinuationResponse(continuation);
    }

    @PostMapping("/customer/register/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void completeRegister(@RequestBody CompleteRegistrationRequest body) {
        registration.completeRegistration(body.continuation(), body.password(), body.email(), body.fullName());
    }

    @PostMapping("/customer/link/start")
    ChallengeResponse startLink(@RequestBody LinkStartRequest body, HttpServletRequest request) {
        var issued = registration.startAccountLink(
                body.registrationContinuation(), body.tenantId(), body.accountNumber(), clientKey(request));
        return new ChallengeResponse(issued.challengeId());
    }

    @PostMapping("/customer/link/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void completeLink(@RequestBody LinkCompleteRequest body) {
        registration.completeAccountLink(
                body.linkChallengeId(), body.phone(), body.code(), body.registrationContinuation());
    }

    @PostMapping("/customer/connection-application")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void apply(@RequestBody ApplicationRequest body) {
        registration.submitConnectionApplication(
                body.registrationContinuation(), body.tenantId(), body.serviceAddress(), body.notes());
    }

    @PostMapping("/password-reset/start")
    ChallengeResponse resetStart(@RequestBody PhoneRequest body, HttpServletRequest request) {
        var issued = registration.startPasswordReset(body.phone(), clientKey(request));
        return new ChallengeResponse(issued.challengeId());
    }

    @PostMapping("/password-reset/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resetComplete(@RequestBody ResetCompleteRequest body) {
        registration.resetPassword(body.phone(), body.code(), body.challengeId(), body.newPassword());
    }

    @PostMapping("/staff-invite/preview")
    StaffInvitationService.InvitePreview staffInvitePreview(@RequestBody StaffInviteTokenRequest body) {
        return staffInvitations.preview(body.tenantId(), body.token());
    }

    @PostMapping("/staff-invite/start")
    ChallengeResponse staffInviteStart(@RequestBody StaffInviteStartRequest body, HttpServletRequest request) {
        var issued = staffInvitations.startAcceptance(body.tenantId(), body.token(), body.phone(), clientKey(request));
        return new ChallengeResponse(issued.challengeId());
    }

    @PostMapping("/staff-invite/verify-phone")
    ContinuationResponse staffInviteVerify(@RequestBody StaffInviteVerifyRequest body) {
        String continuation =
                staffInvitations.verifyAcceptancePhone(body.tenantId(), body.challengeId(), body.phone(), body.code());
        return new ContinuationResponse(continuation);
    }

    @PostMapping("/staff-invite/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void staffInviteComplete(@RequestBody StaffInviteCompleteRequest body) {
        staffInvitations.completeAcceptance(body.tenantId(), body.continuation(), body.password(), body.email());
    }

    private static String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    public record RegisterStartRequest(@NotNull UUID tenantId, @NotBlank String phone) {}

    public record VerifyRequest(@NotNull UUID challengeId, @NotBlank String phone, @NotBlank String code) {}

    public record ContinuationResponse(@NotBlank String continuation) {}

    public record ChallengeResponse(UUID challengeId) {}

    public record CompleteRegistrationRequest(
            @NotBlank String continuation, @NotBlank String password, String email, String fullName) {}

    public record LinkStartRequest(
            @NotBlank String registrationContinuation, @NotNull UUID tenantId, @NotBlank String accountNumber) {}

    public record LinkCompleteRequest(
            @NotNull UUID linkChallengeId,
            @NotBlank String phone,
            @NotBlank String code,
            @NotBlank String registrationContinuation) {}

    public record ApplicationRequest(
            @NotBlank String registrationContinuation,
            @NotNull UUID tenantId,
            String serviceAddress,
            String notes) {}

    public record PhoneRequest(@NotBlank String phone) {}

    public record ResetCompleteRequest(
            @NotBlank String phone, @NotBlank String code, @NotNull UUID challengeId, @NotBlank String newPassword) {}

    public record StaffInviteTokenRequest(@NotNull UUID tenantId, @NotBlank String token) {}

    public record StaffInviteStartRequest(
            @NotNull UUID tenantId, @NotBlank String token, @NotBlank String phone) {}

    public record StaffInviteVerifyRequest(
            @NotNull UUID tenantId, @NotNull UUID challengeId, @NotBlank String phone, @NotBlank String code) {}

    public record StaffInviteCompleteRequest(
            @NotNull UUID tenantId, @NotBlank String continuation, @NotBlank String password, String email) {}
}
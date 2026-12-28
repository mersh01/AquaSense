package com.aquasense.onboarding.api;

import com.aquasense.onboarding.application.PlatformPersonProvisioningService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/platform")
@PreAuthorize("hasRole('PLATFORM_OPERATOR')")
public class PlatformPersonProvisioningController {

    private final PlatformPersonProvisioningService provisioning;

    public PlatformPersonProvisioningController(PlatformPersonProvisioningService provisioning) {
        this.provisioning = provisioning;
    }

    @PostMapping("/operators")
    @ResponseStatus(HttpStatus.CREATED)
    PersonResponse createOperator(@Valid @RequestBody PersonRequest body) {
        return PersonResponse.from(provisioning.createPlatformOperator(
                body.phone(), body.email(), body.fullName(), body.password()));
    }

    @PostMapping("/tenants/{tenantId}/administrators")
    @ResponseStatus(HttpStatus.CREATED)
    PersonResponse createTenantAdministrator(
            @PathVariable UUID tenantId, @Valid @RequestBody TenantAdministratorRequest body) {
        return PersonResponse.from(provisioning.createTenantAdministrator(
                tenantId, body.phone(), body.email(), body.fullName(), body.password(), body.initialRoleCode()));
    }

    public record PersonRequest(
            @NotBlank String phone,
            @NotBlank @Email String email,
            @NotBlank String fullName,
            @NotBlank String password) {}

    public record TenantAdministratorRequest(
            @NotBlank String phone,
            @NotBlank @Email String email,
            @NotBlank String fullName,
            @NotBlank String password,
            String initialRoleCode) {}

    public record PersonResponse(UUID userId, String phoneE164, boolean created) {
        static PersonResponse from(PlatformPersonProvisioningService.ProvisionedPerson person) {
            return new PersonResponse(person.userId(), person.phoneE164(), person.created());
        }
    }
}

package com.aquasense.identity.api;

import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.identity.infrastructure.UserEntity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
public class UserProfileController {

    private final UserIdentityService userIdentityService;

    public UserProfileController(UserIdentityService userIdentityService) {
        this.userIdentityService = userIdentityService;
    }

    @GetMapping("/me")
    UserProfileResponse me() {
        return UserProfileResponse.from(currentUser());
    }

    @PatchMapping("/me")
    UserProfileResponse updateMe(@Valid @RequestBody UpdateUserProfileRequest request) {
        UserEntity user = currentUser();
        if (request.preferredLanguage() != null) {
            user = userIdentityService.updatePreferredLanguage(user, request.preferredLanguage());
        }
        return UserProfileResponse.from(user);
    }

    private UserEntity currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Authentication required");
        }
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            return userIdentityService.syncFromJwt(jwt);
        }
        return userIdentityService.getByIdentityProviderId(authentication.getName());
    }

    public record UpdateUserProfileRequest(@Size(max = 16) String preferredLanguage) {
    }

    public record UserProfileResponse(
            UUID id,
            String identityProviderId,
            String email,
            String fullName,
            String status,
            String preferredLanguage) {
        static UserProfileResponse from(UserEntity entity) {
            return new UserProfileResponse(
                    entity.getId(),
                    entity.getIdentityProviderId(),
                    entity.getEmail(),
                    entity.getFullName(),
                    entity.getStatus(),
                    entity.getPreferredLanguage());
        }
    }
}

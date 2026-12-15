package com.aquasense.identity.api;

import com.aquasense.identity.application.UserIdentityService;
import com.aquasense.identity.infrastructure.UserEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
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
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Authentication required");
        }
        UserEntity user;
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            user = userIdentityService.syncFromJwt(jwt);
        } else {
            user = userIdentityService.getByIdentityProviderId(authentication.getName());
        }
        return UserProfileResponse.from(user);
    }

    public record UserProfileResponse(
            UUID id,
            String identityProviderId,
            String email,
            String fullName,
            String status) {
        static UserProfileResponse from(UserEntity entity) {
            return new UserProfileResponse(
                    entity.getId(),
                    entity.getIdentityProviderId(),
                    entity.getEmail(),
                    entity.getFullName(),
                    entity.getStatus());
        }
    }
}
package com.aquasense.identity.application;

import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.identity.infrastructure.UserEntity;
import com.aquasense.identity.infrastructure.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class UserIdentityService implements UserIdentityApi {

    private final UserRepository userRepository;

    public UserIdentityService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> resolveUserIdFromAuthenticationPrincipal(String principalName) {
        if (principalName == null || principalName.isBlank()) {
            return Optional.empty();
        }
        return userRepository.findByIdentityProviderId(principalName).map(UserEntity::getId);
    }

    @Override
    @Transactional
    public Optional<UUID> resolveUserIdFromAuthentication(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt) {
            return Optional.of(syncFromJwt(jwt).getId());
        }
        String principalName = authentication.getName();
        Optional<UUID> bySubject = resolveUserIdFromAuthenticationPrincipal(principalName);
        if (bySubject.isPresent()) {
            return bySubject;
        }
        if (principalName != null && principalName.contains("@")) {
            return userRepository.findByEmailIgnoreCase(principalName.trim()).map(UserEntity::getId);
        }
        return Optional.empty();
    }

    @Transactional(readOnly = true)
    public UserEntity getByIdentityProviderId(String identityProviderId) {
        return userRepository
                .findByIdentityProviderId(identityProviderId)
                .orElseThrow(() -> new UserNotFoundException(identityProviderId));
    }

    @Transactional
    public UserEntity syncFromJwt(Jwt jwt) {
        String subject = jwt.getSubject();
        UserEntity user = userRepository.findByIdentityProviderId(subject).orElseGet(() -> {
            // Parallel first requests may have observed the same missing subject.
            userRepository.provisionIfAbsent(subject, jwt.getClaimAsString("email"), jwt.getClaimAsString("name"));
            return getByIdentityProviderId(subject);
        });
        applyClaims(user, jwt);
        if ((user.getPhoneE164() == null || user.getPhoneVerifiedAt() == null) && !user.isPhoneVerificationRequired()) {
            user.setPhoneVerificationRequired(true);
            userRepository.save(user);
        }
        return user;
    }

    @Transactional(readOnly = true)
    public UserEntity getById(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> new UserNotFoundByIdException(userId));
    }

    @Transactional
    public UserEntity createUser(String identityProviderId, String email, String fullName) {
        if (userRepository.findByIdentityProviderId(identityProviderId).isPresent()) {
            throw new DuplicateIdentityProviderIdException(identityProviderId);
        }
        UserEntity user = new UserEntity();
        user.setIdentityProviderId(identityProviderId);
        user.setEmail(email);
        user.setFullName(fullName);
        user.setStatus("ACTIVE");
        return userRepository.save(user);
    }

    @Transactional
    public UserEntity findOrCreate(String identityProviderId, String email, String fullName) {
        return userRepository
                .findByIdentityProviderId(identityProviderId)
                .orElseGet(() -> {
                    UserEntity user = new UserEntity();
                    user.setIdentityProviderId(identityProviderId);
                    user.setEmail(email);
                    user.setFullName(fullName);
                    user.setStatus("ACTIVE");
                    return userRepository.save(user);
                });
    }

    private static void applyClaims(UserEntity user, Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        String name = jwt.getClaimAsString("name");
        if (email != null) {
            user.setEmail(email);
        }
        if (name != null) {
            user.setFullName(name);
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new InactiveUserException(user.getIdentityProviderId());
        }
    }
}
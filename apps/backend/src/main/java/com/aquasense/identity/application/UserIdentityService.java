package com.aquasense.identity.application;

import com.aquasense.identity.api.DuplicateEmailException;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.identity.infrastructure.UserEntity;
import com.aquasense.identity.infrastructure.UserRepository;
import com.aquasense.translation.api.TranslationLookupApi;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class UserIdentityService implements UserIdentityApi {

    private final UserRepository userRepository;
    private final TranslationLookupApi translationLookupApi;

    public UserIdentityService(UserRepository userRepository, TranslationLookupApi translationLookupApi) {
        this.userRepository = userRepository;
        this.translationLookupApi = translationLookupApi;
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
        String email = EmailAddresses.normalize(jwt.getClaimAsString("email"));
        UserEntity user = resolveUserForJwt(subject, email, jwt);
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
    public UserEntity updatePreferredLanguage(UserEntity user, String language) {
        if (language == null || language.isBlank()) {
            user.setPreferredLanguage(null);
            return userRepository.save(user);
        }
        String normalized = language.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.length() > 2 && normalized.charAt(2) == '-') {
            normalized = normalized.substring(0, 2);
        }
        if (!translationLookupApi.isEnabledPlatformLanguage(normalized)) {
            throw new InvalidPreferredLanguageException(normalized);
        }
        user.setPreferredLanguage(normalized);
        return userRepository.save(user);
    }

    @Transactional
    public UserEntity createUser(String identityProviderId, String email, String fullName) {
        if (userRepository.findByIdentityProviderId(identityProviderId).isPresent()) {
            throw new DuplicateIdentityProviderIdException(identityProviderId);
        }
        String normalizedEmail = EmailAddresses.normalize(email);
        assertEmailAvailable(normalizedEmail, null);
        UserEntity user = new UserEntity();
        user.setIdentityProviderId(identityProviderId);
        user.setEmail(normalizedEmail);
        user.setFullName(fullName);
        user.setStatus("ACTIVE");
        return userRepository.save(user);
    }

    @Transactional
    public UserEntity findOrCreate(String identityProviderId, String email, String fullName) {
        return userRepository
                .findByIdentityProviderId(identityProviderId)
                .orElseGet(() -> {
                    String normalizedEmail = EmailAddresses.normalize(email);
                    assertEmailAvailable(normalizedEmail, null);
                    UserEntity user = new UserEntity();
                    user.setIdentityProviderId(identityProviderId);
                    user.setEmail(normalizedEmail);
                    user.setFullName(fullName);
                    user.setStatus("ACTIVE");
                    return userRepository.save(user);
                });
    }

    private UserEntity resolveUserForJwt(String subject, String email, Jwt jwt) {
        Optional<UserEntity> bySubject = userRepository.findByIdentityProviderId(subject);
        if (bySubject.isPresent()) {
            return bySubject.get();
        }
        if (email != null) {
            Optional<UserEntity> byEmail = userRepository.findByEmailIgnoreCase(email);
            if (byEmail.isPresent()) {
                UserEntity existing = byEmail.get();
                if (!subject.equals(existing.getIdentityProviderId())) {
                    existing.setIdentityProviderId(subject);
                    userRepository.save(existing);
                }
                return existing;
            }
        }
        assertEmailAvailable(email, null);
        // Parallel first requests may have observed the same missing subject.
        userRepository.provisionIfAbsent(subject, email, jwt.getClaimAsString("name"));
        return getByIdentityProviderId(subject);
    }

    public void assertEmailAvailable(String email, UUID ownerUserId) {
        String normalizedEmail = EmailAddresses.normalize(email);
        if (normalizedEmail == null) {
            return;
        }
        userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(existing -> {
            if (ownerUserId != null && existing.getId().equals(ownerUserId)) {
                return;
            }
            throw new DuplicateEmailException();
        });
    }

    private void applyClaims(UserEntity user, Jwt jwt) {
        String email = EmailAddresses.normalize(jwt.getClaimAsString("email"));
        String name = jwt.getClaimAsString("name");
        if (email != null) {
            Optional<UserEntity> owner = userRepository.findByEmailIgnoreCase(email);
            if (owner.isEmpty() || owner.get().getId().equals(user.getId())) {
                user.setEmail(email);
            }
        }
        if (name != null) {
            user.setFullName(name);
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new InactiveUserException(user.getIdentityProviderId());
        }
    }
}

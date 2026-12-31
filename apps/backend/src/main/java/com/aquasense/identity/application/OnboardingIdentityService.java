package com.aquasense.identity.application;

import com.aquasense.identity.api.DuplicateEmailException;
import com.aquasense.identity.api.OnboardingIdentityApi;
import com.aquasense.identity.infrastructure.UserEntity;
import com.aquasense.identity.infrastructure.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class OnboardingIdentityService implements OnboardingIdentityApi {

    private final UserRepository userRepository;

    public OnboardingIdentityService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findUserIdByPhoneE164(String phoneE164) {
        return userRepository.findByPhoneE164(phoneE164).map(UserEntity::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findUserIdByEmail(String email) {
        String normalized = EmailAddresses.normalize(email);
        if (normalized == null) {
            return Optional.empty();
        }
        return userRepository.findByEmailIgnoreCase(normalized).map(UserEntity::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isPhoneTaken(String phoneE164) {
        return userRepository.findByPhoneE164(phoneE164).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isEmailTaken(String email) {
        String normalized = EmailAddresses.normalize(email);
        return normalized != null && userRepository.existsByEmailIgnoreCase(normalized);
    }

    @Override
    @Transactional
    public UserProvisionResult provisionPhoneUser(
            String keycloakSubject, String phoneE164, String email, String fullName, boolean phoneVerified) {
        String normalizedEmail = EmailAddresses.normalize(email);
        Optional<UserEntity> existingSubject = userRepository.findByIdentityProviderId(keycloakSubject);
        if (existingSubject.isPresent()) {
            UserEntity user = existingSubject.get();
            applyPhone(user, phoneE164, phoneVerified);
            if (normalizedEmail != null) {
                assertEmailAvailable(normalizedEmail, user.getId());
                user.setEmail(normalizedEmail);
            }
            if (fullName != null && !fullName.isBlank()) {
                user.setFullName(fullName);
            }
            userRepository.save(user);
            return new UserProvisionResult(user.getId(), false);
        }
        userRepository.findByPhoneE164(phoneE164).ifPresent(u -> {
            throw new DuplicatePhoneException(phoneE164);
        });
        assertEmailAvailable(normalizedEmail, null);
        UserEntity user = new UserEntity();
        user.setIdentityProviderId(keycloakSubject);
        user.setEmail(normalizedEmail);
        user.setFullName(fullName);
        user.setStatus("ACTIVE");
        applyPhone(user, phoneE164, phoneVerified);
        return new UserProvisionResult(userRepository.save(user).getId(), true);
    }

    @Override
    @Transactional
    public void markPhoneVerified(UUID userId, String phoneE164) {
        UserEntity user = userRepository.findById(userId).orElseThrow(() -> new UserNotFoundByIdException(userId));
        applyPhone(user, phoneE164, true);
        user.setPhoneVerificationRequired(false);
        userRepository.save(user);
    }

    @Override
    @Transactional
    public void setPhoneVerificationRequired(UUID userId, boolean required) {
        UserEntity user = userRepository.findById(userId).orElseThrow(() -> new UserNotFoundByIdException(userId));
        user.setPhoneVerificationRequired(required);
        userRepository.save(user);
    }

    private void assertEmailAvailable(String email, UUID ownerUserId) {
        if (email == null) {
            return;
        }
        userRepository.findByEmailIgnoreCase(email).ifPresent(existing -> {
            if (ownerUserId == null || !existing.getId().equals(ownerUserId)) {
                throw new DuplicateEmailException();
            }
        });
    }

    private static void applyPhone(UserEntity user, String phoneE164, boolean verified) {
        user.setPhoneE164(phoneE164);
        user.setPhone(phoneE164);
        if (verified) {
            user.setPhoneVerifiedAt(Instant.now());
        }
    }
}

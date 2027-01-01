package com.aquasense.onboarding.application;

import com.aquasense.identity.api.RecipientLanguageApi;
import com.aquasense.onboarding.domain.OnboardingRejectedException;
import com.aquasense.shared.phone.PhoneE164;
import com.aquasense.onboarding.domain.VerificationPurpose;
import com.aquasense.translation.api.MessageCatalogApi;
import com.aquasense.onboarding.infrastructure.VerificationChallengeEntity;
import com.aquasense.onboarding.infrastructure.VerificationChallengeRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class OtpChallengeService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final VerificationChallengeRepository challenges;
    private final PasswordEncoder passwordEncoder;
    private final SmsSender smsSender;
    private final SmsRateLimitService rateLimits;
    private final ObjectMapper objectMapper;
    private final MessageCatalogApi messageCatalogApi;
    private final RecipientLanguageApi recipientLanguageApi;
    private final Duration ttl;
    private final int codeLength;

    public OtpChallengeService(
            VerificationChallengeRepository challenges,
            PasswordEncoder passwordEncoder,
            SmsSender smsSender,
            SmsRateLimitService rateLimits,
            ObjectMapper objectMapper,
            MessageCatalogApi messageCatalogApi,
            RecipientLanguageApi recipientLanguageApi,
            @Value("${aquasense.onboarding.otp.ttl-minutes:10}") long ttlMinutes,
            @Value("${aquasense.onboarding.otp.code-length:6}") int codeLength) {
        this.challenges = challenges;
        this.passwordEncoder = passwordEncoder;
        this.smsSender = smsSender;
        this.rateLimits = rateLimits;
        this.objectMapper = objectMapper;
        this.messageCatalogApi = messageCatalogApi;
        this.recipientLanguageApi = recipientLanguageApi;
        this.ttl = Duration.ofMinutes(ttlMinutes);
        this.codeLength = codeLength;
    }

    @Transactional
    public IssuedChallenge issue(
            String rawPhone, VerificationPurpose purpose, UUID tenantId, Map<String, Object> binding, String clientKey) {
        String phone = PhoneE164.normalize(rawPhone);
        rateLimits.assertCanSend(phone, clientKey);
        String code = randomDigits(codeLength);
        VerificationChallengeEntity entity = new VerificationChallengeEntity();
        entity.setPhoneE164(phone);
        entity.setPurpose(purpose.name());
        entity.setTenantId(tenantId);
        entity.setBindingJson(writeBinding(binding));
        entity.setCodeHash(passwordEncoder.encode(code));
        entity.setExpiresAt(Instant.now().plus(ttl));
        entity.setAttemptCount(0);
        VerificationChallengeEntity saved = challenges.save(entity);
        String language = recipientLanguageApi.forSms(phone, tenantId, true);
        smsSender.send(
                phone,
                messageCatalogApi.format(
                        tenantId,
                        language,
                        "sms.otp",
                        Map.of("code", code, "minutes", ttl.toMinutes())));
        return new IssuedChallenge(saved.getId(), phone);
    }

    @Transactional
    public String verifyAndContinue(UUID challengeId, String rawPhone, String code, VerificationPurpose expectedPurpose) {
        VerificationChallengeEntity challenge = loadActive(challengeId, rawPhone, expectedPurpose);
        assertCode(challenge, code);
        challenge.setVerifiedAt(Instant.now());
        String continuation = randomContinuation();
        challenge.setContinuationSecret(continuation);
        challenges.save(challenge);
        return continuation;
    }

    @Transactional
    public VerificationChallengeEntity consumeContinuation(
            String continuation, VerificationPurpose expectedPurpose) {
        VerificationChallengeEntity challenge = challenges
                .findByContinuationSecretAndConsumedAtIsNull(continuation)
                .orElseThrow(OnboardingRejectedException::new);
        if (!expectedPurpose.name().equals(challenge.getPurpose())) {
            throw new OnboardingRejectedException();
        }
        if (challenge.getVerifiedAt() == null || challenge.getExpiresAt().isBefore(Instant.now())) {
            throw new OnboardingRejectedException();
        }
        challenge.setConsumedAt(Instant.now());
        return challenges.save(challenge);
    }

    @Transactional
    public void verifyOnly(UUID challengeId, String rawPhone, String code, VerificationPurpose expectedPurpose) {
        VerificationChallengeEntity challenge = loadActive(challengeId, rawPhone, expectedPurpose);
        assertCode(challenge, code);
        challenge.setVerifiedAt(Instant.now());
        challenge.setConsumedAt(Instant.now());
        challenges.save(challenge);
    }

    private VerificationChallengeEntity loadActive(
            UUID challengeId, String rawPhone, VerificationPurpose expectedPurpose) {
        VerificationChallengeEntity challenge =
                challenges.findById(challengeId).orElseThrow(OnboardingRejectedException::new);
        String phone = PhoneE164.normalize(rawPhone);
        if (!phone.equals(challenge.getPhoneE164())
                || !expectedPurpose.name().equals(challenge.getPurpose())
                || challenge.getConsumedAt() != null
                || challenge.getExpiresAt().isBefore(Instant.now())) {
            throw new OnboardingRejectedException();
        }
        return challenge;
    }

    private void assertCode(VerificationChallengeEntity challenge, String code) {
        if (challenge.getAttemptCount() >= challenge.getMaxAttempts()) {
            throw new OnboardingRejectedException();
        }
        challenge.setAttemptCount(challenge.getAttemptCount() + 1);
        if (code == null || !passwordEncoder.matches(code.trim(), challenge.getCodeHash())) {
            challenges.save(challenge);
            throw new OnboardingRejectedException();
        }
    }

    private String writeBinding(Map<String, Object> binding) {
        if (binding == null || binding.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(binding);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid binding");
        }
    }

    private static String randomDigits(int length) {
        StringBuilder builder = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            builder.append(RANDOM.nextInt(10));
        }
        return builder.toString();
    }

    private static String randomContinuation() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        StringBuilder builder = new StringBuilder();
        for (byte value : bytes) {
            builder.append(String.format("%02x", value));
        }
        return builder.toString();
    }

    public record IssuedChallenge(UUID challengeId, String phoneE164) {}
}
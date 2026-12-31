package com.aquasense.onboarding.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VerificationChallengeRepository extends JpaRepository<VerificationChallengeEntity, UUID> {

    Optional<VerificationChallengeEntity> findByContinuationSecretAndConsumedAtIsNull(String continuationSecret);
}
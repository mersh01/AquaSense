package com.aquasense.onboarding.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ConnectionRegistrationApplicationRepository extends JpaRepository<ConnectionRegistrationApplicationEntity, UUID> {}
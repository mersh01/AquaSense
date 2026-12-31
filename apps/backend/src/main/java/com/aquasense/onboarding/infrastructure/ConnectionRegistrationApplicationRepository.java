package com.aquasense.onboarding.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConnectionRegistrationApplicationRepository
        extends JpaRepository<ConnectionRegistrationApplicationEntity, UUID> {

    List<ConnectionRegistrationApplicationEntity> findTop200ByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    List<ConnectionRegistrationApplicationEntity> findTop200ByTenantIdAndStatusOrderByCreatedAtDesc(
            UUID tenantId, String status);

    Optional<ConnectionRegistrationApplicationEntity> findByIdAndTenantId(UUID id, UUID tenantId);
}
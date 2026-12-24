package com.aquasense.onboarding.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface StaffInvitationRepository extends JpaRepository<StaffInvitationEntity, UUID> {

    Optional<StaffInvitationEntity> findByTenantIdAndTokenHashAndStatus(UUID tenantId, String tokenHash, String status);
}
package com.aquasense.onboarding.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StaffInvitationRepository extends JpaRepository<StaffInvitationEntity, UUID> {

    Optional<StaffInvitationEntity> findByTenantIdAndTokenHashAndStatus(UUID tenantId, String tokenHash, String status);

    Optional<StaffInvitationEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    Optional<StaffInvitationEntity> findByTenantIdAndPhoneE164AndStatus(UUID tenantId, String phoneE164, String status);

    List<StaffInvitationEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
}
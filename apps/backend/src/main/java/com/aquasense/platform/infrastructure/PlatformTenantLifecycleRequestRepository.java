package com.aquasense.platform.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlatformTenantLifecycleRequestRepository
        extends JpaRepository<PlatformTenantLifecycleRequestEntity, UUID> {

    List<PlatformTenantLifecycleRequestEntity> findByStatusOrderByCreatedAtDesc(
            PlatformTenantLifecycleRequestEntity.Status status);

    Optional<PlatformTenantLifecycleRequestEntity> findByTenantIdAndActionAndStatus(
            UUID tenantId,
            PlatformTenantLifecycleRequestEntity.Action action,
            PlatformTenantLifecycleRequestEntity.Status status);
}
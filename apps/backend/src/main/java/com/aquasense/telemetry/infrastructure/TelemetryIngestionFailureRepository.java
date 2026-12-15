package com.aquasense.telemetry.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TelemetryIngestionFailureRepository extends JpaRepository<TelemetryIngestionFailureEntity, UUID> {

    Page<TelemetryIngestionFailureEntity> findByTenantIdOrderByReceivedAtDesc(UUID tenantId, Pageable pageable);

    Page<TelemetryIngestionFailureEntity> findByTenantIdAndDeviceIdOrderByReceivedAtDesc(
            UUID tenantId, UUID deviceId, Pageable pageable);
}
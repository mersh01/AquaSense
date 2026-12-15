package com.aquasense.telemetry.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface MeterReadingRepository extends JpaRepository<MeterReadingEntity, UUID> {

    Optional<MeterReadingEntity> findByTenantIdAndDeviceIdAndMessageId(
            UUID tenantId, UUID deviceId, String messageId);

    Page<MeterReadingEntity> findByTenantIdAndDeviceIdOrderByMeasuredAtDesc(
            UUID tenantId, UUID deviceId, Pageable pageable);

    Optional<MeterReadingEntity> findFirstByTenantIdAndDeviceIdOrderByReceivedAtDesc(UUID tenantId, UUID deviceId);

    long countByTenantIdAndDeviceId(UUID tenantId, UUID deviceId);

    Page<MeterReadingEntity> findByTenantIdAndDeviceIdAndMeasuredAtBetweenOrderByMeasuredAtDesc(
            UUID tenantId, UUID deviceId, Instant measuredFrom, Instant measuredTo, Pageable pageable);

    Page<MeterReadingEntity> findByTenantIdAndDeviceIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(
            UUID tenantId, UUID deviceId, Instant measuredFrom, Instant measuredTo, Pageable pageable);

    Page<MeterReadingEntity> findByTenantIdAndDeviceIdAndMeasuredAtGreaterThanEqualOrderByMeasuredAtDesc(
            UUID tenantId, UUID deviceId, Instant measuredFrom, Pageable pageable);

    Page<MeterReadingEntity> findByTenantIdAndDeviceIdAndMeasuredAtLessThanEqualOrderByMeasuredAtDesc(
            UUID tenantId, UUID deviceId, Instant measuredTo, Pageable pageable);
}
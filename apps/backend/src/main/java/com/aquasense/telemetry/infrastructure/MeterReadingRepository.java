package com.aquasense.telemetry.infrastructure;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface MeterReadingRepository extends JpaRepository<MeterReadingEntity, UUID> {

    Optional<MeterReadingEntity> findByTenantIdAndId(UUID tenantId, UUID id);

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

    Page<MeterReadingEntity> findByTenantIdAndDeviceIdAndValidationStatusInAndMeasuredAtBetweenOrderByMeasuredAtAsc(
            UUID tenantId,
            UUID deviceId,
            java.util.Collection<String> validationStatuses,
            Instant measuredFrom,
            Instant measuredTo,
            Pageable pageable);

    Page<MeterReadingEntity> findByTenantIdAndDeviceIdAndMeasuredAtGreaterThanEqualOrderByMeasuredAtDesc(
            UUID tenantId, UUID deviceId, Instant measuredFrom, Pageable pageable);

    Page<MeterReadingEntity> findByTenantIdAndDeviceIdAndMeasuredAtLessThanEqualOrderByMeasuredAtDesc(
            UUID tenantId, UUID deviceId, Instant measuredTo, Pageable pageable);

    @Query(
            """
            SELECT MAX(m.sequenceNumber) FROM MeterReadingEntity m
            WHERE m.tenantId = :tenantId AND m.deviceId = :deviceId AND m.sequenceNumber IS NOT NULL
            """)
    Optional<Long> findMaxSequenceNumber(@Param("tenantId") UUID tenantId, @Param("deviceId") UUID deviceId);
}
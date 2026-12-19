package com.aquasense.telemetry.infrastructure;

import jakarta.persistence.QueryHint;
import org.hibernate.jpa.HibernateHints;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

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

    interface RegisterReading {
        Instant getMeasuredAt();
        BigDecimal getReadingValue();
        String getReadingUnit();
    }

    // A cursor over scalar columns keeps full-period totals out of the JPA entity cache.
    @QueryHints(@QueryHint(name = HibernateHints.HINT_FETCH_SIZE, value = "500"))
    @Query("""
            SELECT r.measuredAt AS measuredAt, r.readingValue AS readingValue, r.readingUnit AS readingUnit
            FROM MeterReadingEntity r
            WHERE r.tenantId = :tenantId AND r.deviceId = :deviceId
              AND r.validationStatus IN ('ACCEPTED', 'VALIDATED', 'CORRECTED')
              AND r.measuredAt BETWEEN :measuredFrom AND :measuredTo
            ORDER BY r.measuredAt, r.receivedAt, r.id
            """)
    Stream<RegisterReading> streamConsumptionReadings(
            @Param("tenantId") UUID tenantId,
            @Param("deviceId") UUID deviceId,
            @Param("measuredFrom") Instant measuredFrom,
            @Param("measuredTo") Instant measuredTo,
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
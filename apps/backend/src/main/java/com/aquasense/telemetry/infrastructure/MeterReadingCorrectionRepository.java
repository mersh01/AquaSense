package com.aquasense.telemetry.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MeterReadingCorrectionRepository extends JpaRepository<MeterReadingCorrectionEntity, UUID> {

    List<MeterReadingCorrectionEntity> findByTenantIdAndMeterReadingIdOrderByCreatedAtAsc(
            UUID tenantId, UUID meterReadingId);
}

package com.aquasense.telemetry.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TelemetryIngestionFailureRepository extends JpaRepository<TelemetryIngestionFailureEntity, UUID> {}
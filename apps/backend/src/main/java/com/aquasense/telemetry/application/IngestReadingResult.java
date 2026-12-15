package com.aquasense.telemetry.application;

import com.aquasense.telemetry.infrastructure.MeterReadingEntity;

public record IngestReadingResult(MeterReadingEntity reading, boolean duplicate) {}
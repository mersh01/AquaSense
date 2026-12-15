package com.aquasense.telemetry.api;

import com.aquasense.telemetry.application.TelemetryIngestionChannels;
import com.aquasense.telemetry.application.TelemetryIngestionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Labeled development simulator — does not represent verified field hardware (see docs/integration/IOT_PROTOCOL.md).
 */
@RestController
@RequestMapping("/api/v1/telemetry/simulator")
@Tag(name = "Telemetry simulator", description = "Development-only device message simulator (not production hardware)")
public class TelemetrySimulatorController {

    private final TelemetryIngestionService ingestionService;
    private final ObjectMapper objectMapper;

    public TelemetrySimulatorController(TelemetryIngestionService ingestionService, ObjectMapper objectMapper) {
        this.ingestionService = ingestionService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/readings")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.ingest')")
    ResponseEntity<TelemetryController.MeterReadingResponse> ingestSimulator(
            @Valid @RequestBody TelemetryController.IngestReadingRequest request) throws Exception {
        String rawJson = objectMapper.writeValueAsString(request);
        var result = ingestionService.ingest(
                request.externalDeviceId(),
                request.messageId(),
                request.readingValue(),
                request.readingUnit(),
                request.measuredAt(),
                request.sequenceNumber(),
                TelemetryIngestionChannels.SIMULATOR,
                rawJson);
        TelemetryController.MeterReadingResponse body = TelemetryController.MeterReadingResponse.from(result.reading());
        if (result.duplicate()) {
            return ResponseEntity.ok(body);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }
}
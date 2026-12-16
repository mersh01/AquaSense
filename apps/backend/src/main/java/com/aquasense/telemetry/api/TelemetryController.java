package com.aquasense.telemetry.api;

import com.aquasense.telemetry.application.TelemetryIngestionChannels;
import com.aquasense.telemetry.application.TelemetryIngestionFailureQueryService;
import com.aquasense.telemetry.application.TelemetryIngestionFailureReplayService;
import com.aquasense.telemetry.application.TelemetryIngestionService;
import com.aquasense.telemetry.application.ConsumptionIntervalClassification;
import com.aquasense.telemetry.application.TelemetryConsumptionIntervalService;
import com.aquasense.telemetry.application.TelemetryConsumptionTotalService;
import com.aquasense.platform.api.TenantSettingsQueryApi;
import com.aquasense.telemetry.application.TelemetryIngestionSummaryService;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.telemetry.application.TelemetryDeviceScopeResolver;
import com.aquasense.telemetry.application.ConsumptionAnomalyDetectionService;
import com.aquasense.telemetry.application.ManualMeterReadingService;
import com.aquasense.telemetry.application.TelemetryMeasuredRangeResolver;
import com.aquasense.telemetry.application.TelemetryReadingQueryService;
import com.aquasense.telemetry.application.MeterReadingCorrectionService;
import com.aquasense.telemetry.infrastructure.MeterReadingCorrectionEntity;
import com.aquasense.telemetry.infrastructure.MeterReadingEntity;
import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureEntity;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/telemetry")
public class TelemetryController {

    private static final int MAX_PAGE_SIZE = 100;

    private final TelemetryIngestionService ingestionService;
    private final TelemetryReadingQueryService queryService;
    private final TelemetryIngestionFailureQueryService failureQueryService;
    private final TelemetryIngestionFailureReplayService failureReplayService;
    private final TelemetryIngestionSummaryService ingestionSummaryService;
    private final TelemetryConsumptionIntervalService consumptionIntervalService;
    private final TelemetryConsumptionTotalService consumptionTotalService;
    private final TelemetryDeviceScopeResolver deviceScopeResolver;
    private final TelemetryMeasuredRangeResolver measuredRangeResolver;
    private final TenantSettingsQueryApi tenantSettingsQueryApi;
    private final MeterReadingCorrectionService correctionService;
    private final ConsumptionAnomalyDetectionService anomalyDetectionService;
    private final ManualMeterReadingService manualMeterReadingService;

    public TelemetryController(
            TelemetryIngestionService ingestionService,
            TelemetryReadingQueryService queryService,
            TelemetryIngestionFailureQueryService failureQueryService,
            TelemetryIngestionFailureReplayService failureReplayService,
            TelemetryIngestionSummaryService ingestionSummaryService,
            TelemetryConsumptionIntervalService consumptionIntervalService,
            TelemetryConsumptionTotalService consumptionTotalService,
            TelemetryDeviceScopeResolver deviceScopeResolver,
            TelemetryMeasuredRangeResolver measuredRangeResolver,
            TenantSettingsQueryApi tenantSettingsQueryApi,
            MeterReadingCorrectionService correctionService,
            ConsumptionAnomalyDetectionService anomalyDetectionService,
            ManualMeterReadingService manualMeterReadingService) {
        this.ingestionService = ingestionService;
        this.queryService = queryService;
        this.failureQueryService = failureQueryService;
        this.failureReplayService = failureReplayService;
        this.ingestionSummaryService = ingestionSummaryService;
        this.consumptionIntervalService = consumptionIntervalService;
        this.consumptionTotalService = consumptionTotalService;
        this.deviceScopeResolver = deviceScopeResolver;
        this.measuredRangeResolver = measuredRangeResolver;
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
        this.correctionService = correctionService;
        this.anomalyDetectionService = anomalyDetectionService;
        this.manualMeterReadingService = manualMeterReadingService;
    }

    @PostMapping("/readings")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.ingest')")
    ResponseEntity<MeterReadingResponse> ingest(@Valid @RequestBody IngestReadingRequest request) {
        String rawPayloadJson = request.rawPayload() != null ? request.rawPayload().toString() : null;
        var result = ingestionService.ingest(
                request.externalDeviceId(),
                request.messageId(),
                request.readingValue(),
                request.readingUnit(),
                request.measuredAt(),
                request.sequenceNumber(),
                TelemetryIngestionChannels.HTTP_API,
                rawPayloadJson);
        MeterReadingResponse body = MeterReadingResponse.from(result.reading());
        if (result.duplicate()) {
            return ResponseEntity.ok(body);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @GetMapping("/ingestion-failures")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.read')")
    PagedIngestionFailureResponse listIngestionFailures(
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) UUID serviceConnectionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        UUID resolvedDeviceId = deviceId;
        if (serviceConnectionId != null) {
            resolvedDeviceId = deviceScopeResolver.resolveDeviceId(null, serviceConnectionId);
        }
        Page<TelemetryIngestionFailureEntity> result = failureQueryService.list(
                resolvedDeviceId, PageRequest.of(page, safeSize, Sort.by("receivedAt").descending()));
        return PagedIngestionFailureResponse.from(result);
    }

    @PostMapping("/ingestion-failures/{failureId}/replay")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.replay')")
    ReplayIngestionFailureResponse replayIngestionFailure(
            @PathVariable UUID failureId, @Valid @RequestBody IngestReadingRequest request) {
        String rawPayloadJson = request.rawPayload() != null ? request.rawPayload().toString() : null;
        var result = failureReplayService.replay(
                failureId,
                request.externalDeviceId(),
                request.messageId(),
                request.readingValue(),
                request.readingUnit(),
                request.measuredAt(),
                request.sequenceNumber(),
                rawPayloadJson);
        return new ReplayIngestionFailureResponse(result.readingId(), result.duplicate());
    }

    @PostMapping("/ingestion-failures/{failureId}/discard")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.replay')")
    void discardIngestionFailure(@PathVariable UUID failureId) {
        failureReplayService.discard(failureId);
    }

    @GetMapping("/ingestion-summary")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.read')")
    IngestionSummaryResponse ingestionSummary(
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) UUID serviceConnectionId,
            @RequestParam(required = false) Long offlineThresholdHours) {
        UUID resolved = deviceScopeResolver.resolveDeviceId(deviceId, serviceConnectionId);
        long threshold = offlineThresholdHours != null
                ? Math.min(
                        Math.max(offlineThresholdHours, TenantSettingsQueryApi.MIN_DEVICE_OFFLINE_THRESHOLD_HOURS),
                        TenantSettingsQueryApi.MAX_DEVICE_OFFLINE_THRESHOLD_HOURS)
                : tenantSettingsQueryApi.resolveDeviceOfflineThresholdHours(TenantContext.requireTenantId());
        var summary = ingestionSummaryService.summarizeForDevice(resolved, threshold);
        return IngestionSummaryResponse.from(summary);
    }

    @GetMapping("/consumption-intervals")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.read')")
    java.util.List<ConsumptionIntervalResponse> consumptionIntervals(
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) UUID serviceConnectionId,
            @RequestParam(required = false) UUID billingPeriodId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredTo) {
        UUID resolved = deviceScopeResolver.resolveDeviceId(deviceId, serviceConnectionId);
        var range = measuredRangeResolver.resolve(billingPeriodId, measuredFrom, measuredTo);
        return consumptionIntervalService
                .intervalsForDevice(resolved, range.measuredFrom(), range.measuredTo())
                .stream()
                .map(ConsumptionIntervalResponse::from)
                .toList();
    }

    @GetMapping("/consumption-totals")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.read')")
    ConsumptionTotalResponse consumptionTotals(
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) UUID serviceConnectionId,
            @RequestParam(required = false) UUID billingPeriodId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredTo) {
        UUID resolved = deviceScopeResolver.resolveDeviceId(deviceId, serviceConnectionId);
        var range = measuredRangeResolver.resolve(billingPeriodId, measuredFrom, measuredTo);
        return ConsumptionTotalResponse.from(
                consumptionTotalService.totalsForDevice(resolved, range.measuredFrom(), range.measuredTo()),
                range.billingPeriodId());
    }

    @GetMapping("/readings")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.read')")
    PagedMeterReadingResponse list(
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) UUID serviceConnectionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        UUID resolved = deviceScopeResolver.resolveDeviceId(deviceId, serviceConnectionId);
        Page<MeterReadingEntity> result = queryService.listForDevice(
                resolved,
                measuredFrom,
                measuredTo,
                PageRequest.of(page, safeSize, Sort.by("measuredAt").descending()));
        return PagedMeterReadingResponse.from(result);
    }

    public record IngestReadingRequest(
            @NotBlank @Size(max = 150) String externalDeviceId,
            @NotBlank @Size(max = 150) String messageId,
            @NotNull BigDecimal readingValue,
            @NotBlank @Size(max = 20) String readingUnit,
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredAt,
            Long sequenceNumber,
            JsonNode rawPayload) {
    }

    public record MeterReadingResponse(
            UUID id,
            UUID deviceId,
            String messageId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            Instant receivedAt,
            String validationStatus,
            String ingestionChannel,
            String payloadSha256,
            String calculationVersion,
            JsonNode rawPayload) {
        static MeterReadingResponse from(MeterReadingEntity entity, JsonNode rawPayload) {
            return new MeterReadingResponse(
                    entity.getId(),
                    entity.getDeviceId(),
                    entity.getMessageId(),
                    entity.getReadingValue(),
                    entity.getReadingUnit(),
                    entity.getMeasuredAt(),
                    entity.getReceivedAt(),
                    entity.getValidationStatus(),
                    entity.getIngestionChannel(),
                    entity.getPayloadSha256(),
                    entity.getCalculationVersion(),
                    rawPayload);
        }

        static MeterReadingResponse from(MeterReadingEntity entity) {
            return from(entity, null);
        }
    }

    public record ConsumptionIntervalResponse(
            Instant periodStart,
            Instant periodEnd,
            BigDecimal startRegisterReading,
            BigDecimal endRegisterReading,
            BigDecimal consumption,
            String unit,
            ConsumptionIntervalClassification classification,
            boolean billable) {
        static ConsumptionIntervalResponse from(TelemetryConsumptionIntervalService.ConsumptionInterval interval) {
            return new ConsumptionIntervalResponse(
                    interval.periodStart(),
                    interval.periodEnd(),
                    interval.startRegisterReading(),
                    interval.endRegisterReading(),
                    interval.consumption(),
                    interval.unit(),
                    interval.classification(),
                    interval.billable());
        }
    }

    public record ConsumptionTotalResponse(
            UUID deviceId,
            UUID billingPeriodId,
            Instant measuredFrom,
            Instant measuredTo,
            String unit,
            BigDecimal billableConsumption,
            BigDecimal excludedAnomalyVolume,
            long billableIntervalCount,
            long anomalyIntervalCount,
            long totalIntervalCount) {
        static ConsumptionTotalResponse from(
                TelemetryConsumptionTotalService.ConsumptionTotal total, UUID billingPeriodId) {
            return new ConsumptionTotalResponse(
                    total.deviceId(),
                    billingPeriodId,
                    total.measuredFrom(),
                    total.measuredTo(),
                    total.unit(),
                    total.billableConsumption(),
                    total.excludedAnomalyVolume(),
                    total.billableIntervalCount(),
                    total.anomalyIntervalCount(),
                    total.totalIntervalCount());
        }
    }

    public record IngestionSummaryResponse(
            UUID deviceId,
            long acceptedReadingCount,
            long failureCountLast24Hours,
            long totalFailureCount,
            Instant lastReadingReceivedAt,
            Instant lastMeasuredAt,
            Long latestIngestLagSeconds,
            Instant lastFailureAt,
            Instant lastSeenAt,
            Long secondsSinceLastCommunication,
            long offlineThresholdHours,
            String communicationStatus) {
        static IngestionSummaryResponse from(TelemetryIngestionSummaryService.TelemetryIngestionSummary summary) {
            return new IngestionSummaryResponse(
                    summary.deviceId(),
                    summary.acceptedReadingCount(),
                    summary.failureCountLast24Hours(),
                    summary.totalFailureCount(),
                    summary.lastReadingReceivedAt(),
                    summary.lastMeasuredAt(),
                    summary.latestIngestLagSeconds(),
                    summary.lastFailureAt(),
                    summary.lastSeenAt(),
                    summary.secondsSinceLastCommunication(),
                    summary.offlineThresholdHours(),
                    summary.communicationStatus().name());
        }
    }

    public record ReplayIngestionFailureResponse(UUID readingId, boolean duplicate) {}

    public record IngestionFailureResponse(
            UUID id,
            UUID deviceId,
            String externalDeviceId,
            String messageId,
            String failureCode,
            String failureDetail,
            Instant receivedAt,
            String replayStatus,
            Instant replayedAt,
            UUID replayReadingId,
            Instant discardedAt,
            java.util.Map<String, Object> quarantinePayload) {
        static IngestionFailureResponse from(TelemetryIngestionFailureEntity entity) {
            return new IngestionFailureResponse(
                    entity.getId(),
                    entity.getDeviceId(),
                    entity.getExternalDeviceId(),
                    entity.getMessageId(),
                    entity.getFailureCode(),
                    entity.getFailureDetail(),
                    entity.getReceivedAt(),
                    entity.getReplayStatus(),
                    entity.getReplayedAt(),
                    entity.getReplayReadingId(),
                    entity.getDiscardedAt(),
                    entity.getQuarantinePayload());
        }
    }

    public record PagedIngestionFailureResponse(
            java.util.List<IngestionFailureResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {
        static PagedIngestionFailureResponse from(Page<TelemetryIngestionFailureEntity> page) {
            return new PagedIngestionFailureResponse(
                    page.getContent().stream().map(IngestionFailureResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    public record PagedMeterReadingResponse(
            java.util.List<MeterReadingResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {
        static PagedMeterReadingResponse from(Page<MeterReadingEntity> page) {
            return new PagedMeterReadingResponse(
                    page.getContent().stream().map(MeterReadingResponse::from).toList(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages());
        }
    }

    @PostMapping("/readings/{readingId}/correct")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.correct')")
    ReadingCorrectionResultResponse correctReading(
            @PathVariable UUID readingId, @Valid @RequestBody CorrectReadingRequest request) {
        MeterReadingCorrectionService.CorrectionResult result = correctionService.correct(
                readingId,
                request.correctedValue(),
                request.correctedUnit(),
                request.reason(),
                request.calculationVersion());
        return new ReadingCorrectionResultResponse(
                MeterReadingResponse.from(result.reading()),
                MeterReadingCorrectionResponse.from(result.correction()));
    }

    @GetMapping("/readings/{readingId}/corrections")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.read')")
    java.util.List<MeterReadingCorrectionResponse> listReadingCorrections(@PathVariable UUID readingId) {
        return correctionService.listCorrections(readingId).stream()
                .map(MeterReadingCorrectionResponse::from)
                .toList();
    }

    public record CorrectReadingRequest(
            @NotNull BigDecimal correctedValue,
            String correctedUnit,
            @NotBlank String reason,
            @Size(max = 50) String calculationVersion) {}

    public record MeterReadingCorrectionResponse(
            UUID id,
            UUID meterReadingId,
            BigDecimal originalValue,
            BigDecimal correctedValue,
            String originalUnit,
            String correctedUnit,
            String reason,
            UUID actorUserId,
            String calculationVersion,
            Instant createdAt) {
        static MeterReadingCorrectionResponse from(MeterReadingCorrectionEntity e) {
            return new MeterReadingCorrectionResponse(
                    e.getId(),
                    e.getMeterReadingId(),
                    e.getOriginalValue(),
                    e.getCorrectedValue(),
                    e.getOriginalUnit(),
                    e.getCorrectedUnit(),
                    e.getReason(),
                    e.getActorUserId(),
                    e.getCalculationVersion(),
                    e.getCreatedAt());
        }
    }

    public record ReadingCorrectionResultResponse(
            MeterReadingResponse reading, MeterReadingCorrectionResponse correction) {}

    @PostMapping("/anomaly-check")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.read')")
    ConsumptionAnomalyDetectionService.AnomalyEvaluationResult evaluateAnomalies(
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) UUID serviceConnectionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredTo) {
        UUID resolvedDeviceId = deviceScopeResolver.resolveDeviceId(deviceId, serviceConnectionId);
        var range = measuredRangeResolver.resolve(null, measuredFrom, measuredTo);
        return anomalyDetectionService.evaluateDevice(resolvedDeviceId, range.measuredFrom(), range.measuredTo());
    }

    @PostMapping("/manual-readings")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.manual.submit')")
    ManualMeterReadingService.ManualReadingView submitManualReading(
            @Valid @RequestBody SubmitManualReadingRequest request) {
        UUID resolvedDeviceId = deviceScopeResolver.resolveDeviceId(request.deviceId(), request.serviceConnectionId());
        return manualMeterReadingService.submit(
                resolvedDeviceId,
                request.readingValue(),
                request.readingUnit(),
                request.measuredAt(),
                request.evidenceStorageUri(),
                request.evidenceNotes());
    }

    @GetMapping("/manual-readings")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.read')")
    PagedManualReadingResponse listManualReadings(
            @RequestParam(required = false) UUID deviceId,
            @RequestParam(required = false) UUID serviceConnectionId,
            @RequestParam(required = false) String approvalStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        UUID resolvedDeviceId = (deviceId != null || serviceConnectionId != null)
                ? deviceScopeResolver.resolveDeviceId(deviceId, serviceConnectionId)
                : null;
        Page<ManualMeterReadingService.ManualReadingView> result = manualMeterReadingService.list(
                resolvedDeviceId, approvalStatus, PageRequest.of(page, safeSize));
        return new PagedManualReadingResponse(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @PostMapping("/manual-readings/{submissionId}/approve")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.manual.approve')")
    ManualMeterReadingService.ManualReadingView approveManualReading(
            @PathVariable UUID submissionId, @RequestBody(required = false) ReviewManualReadingRequest request) {
        return manualMeterReadingService.approve(submissionId, request != null ? request.reviewNotes() : null);
    }

    @PostMapping("/manual-readings/{submissionId}/reject")
    @PreAuthorize("@permissionAuthorizer.hasTenantPermission('telemetry.manual.approve')")
    ManualMeterReadingService.ManualReadingView rejectManualReading(
            @PathVariable UUID submissionId, @Valid @RequestBody RejectManualReadingRequest request) {
        return manualMeterReadingService.reject(submissionId, request.reviewNotes());
    }

    public record SubmitManualReadingRequest(
            UUID deviceId,
            UUID serviceConnectionId,
            @NotNull BigDecimal readingValue,
            @NotBlank @Size(max = 20) String readingUnit,
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant measuredAt,
            @NotBlank String evidenceStorageUri,
            String evidenceNotes) {}

    public record ReviewManualReadingRequest(String reviewNotes) {}

    public record RejectManualReadingRequest(@NotBlank String reviewNotes) {}

    public record PagedManualReadingResponse(
            java.util.List<ManualMeterReadingService.ManualReadingView> content,
            int page,
            int size,
            long totalElements,
            int totalPages) {}
}
package com.aquasense.telemetry.application;

import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.device.api.DeviceTelemetryApi;
import com.aquasense.file.api.FileQueryApi;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.platform.api.TenantSettingsQueryApi;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.telemetry.infrastructure.ManualMeterReadingSubmissionEntity;
import com.aquasense.telemetry.infrastructure.ManualMeterReadingSubmissionRepository;
import com.aquasense.telemetry.infrastructure.MeterReadingEntity;
import com.aquasense.telemetry.infrastructure.MeterReadingRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ManualMeterReadingService {

    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String READING_STATUS_VALIDATED = "VALIDATED";
    private static final String CALCULATION_VERSION_MANUAL = "manual-v1";
    private static final UUID DEV_PLACEHOLDER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final DeviceQueryApi deviceQueryApi;
    private final DeviceTelemetryApi deviceTelemetryApi;
    private final FileQueryApi fileQueryApi;
    private final TenantSettingsQueryApi tenantSettingsQueryApi;
    private final TelemetryMessageValidator messageValidator;
    private final MeterReadingRepository readingRepository;
    private final ManualMeterReadingSubmissionRepository submissionRepository;
    private final UserIdentityApi userIdentityApi;

    public ManualMeterReadingService(
            DeviceQueryApi deviceQueryApi,
            DeviceTelemetryApi deviceTelemetryApi,
            FileQueryApi fileQueryApi,
            TenantSettingsQueryApi tenantSettingsQueryApi,
            TelemetryMessageValidator messageValidator,
            MeterReadingRepository readingRepository,
            ManualMeterReadingSubmissionRepository submissionRepository,
            UserIdentityApi userIdentityApi) {
        this.deviceQueryApi = deviceQueryApi;
        this.deviceTelemetryApi = deviceTelemetryApi;
        this.fileQueryApi = fileQueryApi;
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
        this.messageValidator = messageValidator;
        this.readingRepository = readingRepository;
        this.submissionRepository = submissionRepository;
        this.userIdentityApi = userIdentityApi;
    }

    @Transactional
    public ManualReadingView submit(
            UUID deviceId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            String evidenceStorageUri,
            String evidenceNotes) {
        return submit(deviceId, readingValue, readingUnit, measuredAt, evidenceStorageUri, evidenceNotes, false);
    }

    ManualReadingView submit(
            UUID deviceId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            String evidenceStorageUri,
            String evidenceNotes,
            boolean requireInstallation) {
        UUID tenantId = TenantContext.requireTenantId();
        var deviceRef = deviceQueryApi
                .findById(tenantId, deviceId)
                .orElseThrow(() -> new UnknownDeviceException(deviceId.toString()));

        messageValidator.validate(readingValue, readingUnit, measuredAt, null);

        if (evidenceStorageUri == null || evidenceStorageUri.isBlank()) {
            throw new InvalidTelemetryException("MISSING_EVIDENCE", "evidenceStorageUri is required");
        }
        String trimmedUri = evidenceStorageUri.trim();
        if (trimmedUri.startsWith("aquasense-file://")) {
            fileQueryApi.assertReadableStorageUri(tenantId, trimmedUri);
        }

        boolean requireApproval = tenantSettingsQueryApi.resolveManualReadingsRequireApproval(tenantId);
        UUID actorId = resolveCurrentUserId();

        UUID installationId = deviceTelemetryApi.findActiveInstallationId(tenantId, deviceRef.id()).orElse(null);
        // Auto-approval records successful communication, which can otherwise activate an uninstalled device.
        if (requireInstallation && installationId == null) {
            throw new ManualReadingStateException("Field readings require an installed meter");
        }
        MeterReadingEntity reading = new MeterReadingEntity();
        reading.setTenantId(tenantId);
        reading.setDeviceId(deviceRef.id());
        reading.setInstallationId(installationId);
        reading.setMessageId("manual-" + UUID.randomUUID());
        reading.setReadingValue(readingValue);
        reading.setReadingUnit(readingUnit.trim());
        reading.setMeasuredAt(measuredAt);
        reading.setValidationStatus(requireApproval ? STATUS_PENDING : READING_STATUS_VALIDATED);
        reading.setIngestionChannel(TelemetryIngestionChannels.MANUAL);
        reading.setCalculationVersion(CALCULATION_VERSION_MANUAL);
        MeterReadingEntity savedReading = readingRepository.save(reading);

        if (!requireApproval) {
            deviceTelemetryApi.recordSuccessfulCommunication(tenantId, deviceRef.id(), Instant.now());
        }

        ManualMeterReadingSubmissionEntity submission = new ManualMeterReadingSubmissionEntity();
        submission.setTenantId(tenantId);
        submission.setDeviceId(deviceRef.id());
        submission.setMeterReadingId(savedReading.getId());
        submission.setEvidenceStorageUri(trimmedUri);
        submission.setEvidenceNotes(evidenceNotes != null && !evidenceNotes.isBlank() ? evidenceNotes.trim() : null);
        submission.setApprovalStatus(requireApproval ? STATUS_PENDING : STATUS_APPROVED);
        submission.setSubmittedBy(actorId);
        ManualMeterReadingSubmissionEntity savedSubmission = submissionRepository.save(submission);

        return toView(savedSubmission, savedReading);
    }

    @Transactional
    public ManualReadingView approve(UUID submissionId, String reviewNotes) {
        UUID tenantId = TenantContext.requireTenantId();
        ManualMeterReadingSubmissionEntity submission = submissionRepository
                .findByTenantIdAndId(tenantId, submissionId)
                .orElseThrow(() -> new ManualReadingNotFoundException(submissionId));
        if (!STATUS_PENDING.equals(submission.getApprovalStatus())) {
            throw new ManualReadingStateException("Manual reading submission is not PENDING");
        }
        UUID reviewerId = resolveCurrentUserId();
        if (reviewerId.equals(submission.getSubmittedBy())) {
            throw new SelfApprovalNotAllowedException();
        }

        MeterReadingEntity reading = readingRepository
                .findByTenantIdAndId(tenantId, submission.getMeterReadingId())
                .orElseThrow(() -> new ManualReadingNotFoundException(submissionId));

        submission.setApprovalStatus(STATUS_APPROVED);
        submission.setReviewedBy(reviewerId);
        submission.setReviewedAt(Instant.now());
        submission.setReviewNotes(reviewNotes != null && !reviewNotes.isBlank() ? reviewNotes.trim() : null);
        ManualMeterReadingSubmissionEntity savedSubmission = submissionRepository.save(submission);

        reading.setValidationStatus(READING_STATUS_VALIDATED);
        MeterReadingEntity savedReading = readingRepository.save(reading);
        deviceTelemetryApi.recordSuccessfulCommunication(tenantId, reading.getDeviceId(), Instant.now());

        return toView(savedSubmission, savedReading);
    }

    @Transactional
    public ManualReadingView reject(UUID submissionId, String reviewNotes) {
        if (reviewNotes == null || reviewNotes.isBlank()) {
            throw new InvalidTelemetryException("MISSING_REVIEW_NOTES", "reviewNotes is required when rejecting");
        }
        UUID tenantId = TenantContext.requireTenantId();
        ManualMeterReadingSubmissionEntity submission = submissionRepository
                .findByTenantIdAndId(tenantId, submissionId)
                .orElseThrow(() -> new ManualReadingNotFoundException(submissionId));
        if (!STATUS_PENDING.equals(submission.getApprovalStatus())) {
            throw new ManualReadingStateException("Manual reading submission is not PENDING");
        }
        UUID reviewerId = resolveCurrentUserId();
        if (reviewerId.equals(submission.getSubmittedBy())) {
            throw new SelfApprovalNotAllowedException();
        }

        MeterReadingEntity reading = readingRepository
                .findByTenantIdAndId(tenantId, submission.getMeterReadingId())
                .orElseThrow(() -> new ManualReadingNotFoundException(submissionId));

        submission.setApprovalStatus(STATUS_REJECTED);
        submission.setReviewedBy(reviewerId);
        submission.setReviewedAt(Instant.now());
        submission.setReviewNotes(reviewNotes.trim());
        ManualMeterReadingSubmissionEntity savedSubmission = submissionRepository.save(submission);

        reading.setValidationStatus(STATUS_REJECTED);
        MeterReadingEntity savedReading = readingRepository.save(reading);

        return toView(savedSubmission, savedReading);
    }

    @Transactional(readOnly = true)
    public Page<ManualReadingView> list(UUID deviceId, String approvalStatus, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        String normalizedStatus = approvalStatus != null && !approvalStatus.isBlank()
                ? approvalStatus.trim().toUpperCase()
                : null;
        Page<ManualMeterReadingSubmissionEntity> page =
                submissionRepository.search(tenantId, deviceId, normalizedStatus, pageable);
        var readingIds = page.getContent().stream()
                .map(ManualMeterReadingSubmissionEntity::getMeterReadingId)
                .distinct()
                .toList();
        Map<UUID, MeterReadingEntity> readingsById = readingIds.isEmpty()
                ? Map.of()
                : readingRepository.findAllById(readingIds).stream()
                        .collect(Collectors.toMap(MeterReadingEntity::getId, Function.identity()));
        return page.map(sub -> toView(sub, readingsById.get(sub.getMeterReadingId())));
    }

    private ManualReadingView toView(
            ManualMeterReadingSubmissionEntity submission, MeterReadingEntity reading) {
        return new ManualReadingView(
                submission.getId(),
                submission.getDeviceId(),
                submission.getMeterReadingId(),
                reading != null ? reading.getReadingValue() : null,
                reading != null ? reading.getReadingUnit() : null,
                reading != null ? reading.getMeasuredAt() : null,
                reading != null ? reading.getValidationStatus() : null,
                submission.getEvidenceStorageUri(),
                submission.getEvidenceNotes(),
                submission.getApprovalStatus(),
                submission.getSubmittedBy(),
                submission.getSubmittedAt(),
                submission.getReviewedBy(),
                submission.getReviewedAt(),
                submission.getReviewNotes());
    }

    private UUID resolveCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return DEV_PLACEHOLDER;
        }
        return userIdentityApi
                .resolveUserIdFromAuthentication(authentication)
                .orElse(DEV_PLACEHOLDER);
    }

    public record ManualReadingView(
            UUID id,
            UUID deviceId,
            UUID meterReadingId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            String validationStatus,
            String evidenceStorageUri,
            String evidenceNotes,
            String approvalStatus,
            UUID submittedBy,
            Instant submittedAt,
            UUID reviewedBy,
            Instant reviewedAt,
            String reviewNotes) {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class ManualReadingNotFoundException extends RuntimeException {
        public ManualReadingNotFoundException(UUID id) {
            super("Manual meter reading submission not found: " + id);
        }
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    public static class ManualReadingStateException extends RuntimeException {
        public ManualReadingStateException(String message) {
            super(message);
        }
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    public static class SelfApprovalNotAllowedException extends RuntimeException {
        public SelfApprovalNotAllowedException() {
            super("Submitter cannot approve or reject their own manual meter reading");
        }
    }
}

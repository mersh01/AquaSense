package com.aquasense.telemetry.application;

import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureEntity;
import com.aquasense.telemetry.infrastructure.TelemetryIngestionFailureRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
public class TelemetryIngestionFailureReplayService {

    private final TelemetryIngestionFailureRepository failureRepository;
    private final TelemetryIngestionService ingestionService;
    private final UserIdentityApi userIdentityApi;

    public TelemetryIngestionFailureReplayService(
            TelemetryIngestionFailureRepository failureRepository,
            TelemetryIngestionService ingestionService,
            UserIdentityApi userIdentityApi) {
        this.failureRepository = failureRepository;
        this.ingestionService = ingestionService;
        this.userIdentityApi = userIdentityApi;
    }

    @Transactional
    public ReplayResult replay(
            UUID failureId,
            String externalDeviceId,
            String messageId,
            BigDecimal readingValue,
            String readingUnit,
            Instant measuredAt,
            Long sequenceNumber,
            String rawPayloadJson) {
        TelemetryIngestionFailureEntity failure = requireQuarantined(failureId);
        UUID actorUserId = requireActorUserId();
        if (!failure.getExternalDeviceId().equals(externalDeviceId)) {
            throw new ReplayValidationException("externalDeviceId must match the quarantined failure record");
        }
        var result = ingestionService.ingest(
                externalDeviceId,
                messageId,
                readingValue,
                readingUnit,
                measuredAt,
                sequenceNumber,
                TelemetryIngestionChannels.HTTP_API,
                rawPayloadJson);
        failure.setReplayStatus(TelemetryIngestionFailureEntity.STATUS_REPLAYED);
        failure.setReplayedAt(Instant.now());
        failure.setReplayedByUserId(actorUserId);
        failure.setReplayReadingId(result.reading().getId());
        failureRepository.save(failure);
        return new ReplayResult(result.reading().getId(), result.duplicate());
    }

    @Transactional
    public void discard(UUID failureId) {
        TelemetryIngestionFailureEntity failure = requireQuarantined(failureId);
        UUID actorUserId = requireActorUserId();
        failure.setReplayStatus(TelemetryIngestionFailureEntity.STATUS_DISCARDED);
        failure.setDiscardedAt(Instant.now());
        failure.setDiscardedByUserId(actorUserId);
        failureRepository.save(failure);
    }

    private TelemetryIngestionFailureEntity requireQuarantined(UUID failureId) {
        UUID tenantId = TenantContext.requireTenantId();
        TelemetryIngestionFailureEntity failure = failureRepository
                .findByTenantIdAndId(tenantId, failureId)
                .orElseThrow(() -> new TelemetryIngestionFailureNotFoundException(failureId));
        if (!TelemetryIngestionFailureEntity.STATUS_QUARANTINED.equals(failure.getReplayStatus())) {
            throw new FailureNotReplayableException("Failure is not in QUARANTINED status");
        }
        if (failure.getDeviceId() == null) {
            throw new FailureNotReplayableException("Failure is not associated with a registered device");
        }
        return failure;
    }

    private UUID requireActorUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Authentication required");
        }
        return userIdentityApi
                .resolveUserIdFromAuthenticationPrincipal(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("Authenticated user profile required"));
    }

    public record ReplayResult(UUID readingId, boolean duplicate) {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class TelemetryIngestionFailureNotFoundException extends RuntimeException {
        public TelemetryIngestionFailureNotFoundException(UUID failureId) {
            super("Telemetry ingestion failure not found: " + failureId);
        }
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    public static class FailureNotReplayableException extends RuntimeException {
        public FailureNotReplayableException(String message) {
            super(message);
        }
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public static class ReplayValidationException extends RuntimeException {
        public ReplayValidationException(String message) {
            super(message);
        }
    }
}
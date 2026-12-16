package com.aquasense.telemetry.application;

import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.telemetry.infrastructure.MeterReadingCorrectionEntity;
import com.aquasense.telemetry.infrastructure.MeterReadingCorrectionRepository;
import com.aquasense.telemetry.infrastructure.MeterReadingEntity;
import com.aquasense.telemetry.infrastructure.MeterReadingRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class MeterReadingCorrectionService {

    public static final String STATUS_CORRECTED = "CORRECTED";
    private static final Set<String> SUPPORTED_UNITS = Set.of("m3", "L", "gal");
    private static final UUID DEV_PLACEHOLDER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final MeterReadingRepository readingRepository;
    private final MeterReadingCorrectionRepository correctionRepository;
    private final UserIdentityApi userIdentityApi;

    public MeterReadingCorrectionService(
            MeterReadingRepository readingRepository,
            MeterReadingCorrectionRepository correctionRepository,
            UserIdentityApi userIdentityApi) {
        this.readingRepository = readingRepository;
        this.correctionRepository = correctionRepository;
        this.userIdentityApi = userIdentityApi;
    }

    @Transactional
    public CorrectionResult correct(
            UUID readingId,
            BigDecimal correctedValue,
            String correctedUnit,
            String reason,
            String calculationVersion) {
        if (correctedValue == null || correctedValue.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidTelemetryException("INVALID_CORRECTION_VALUE", "correctedValue must be non-negative");
        }
        String effectiveUnit = correctedUnit != null && !correctedUnit.isBlank() ? correctedUnit.trim() : null;
        if (effectiveUnit != null && !SUPPORTED_UNITS.contains(effectiveUnit)) {
            throw new InvalidTelemetryException("INVALID_CORRECTION_UNIT", "Unsupported unit: " + effectiveUnit);
        }
        if (reason == null || reason.isBlank()) {
            throw new InvalidTelemetryException("MISSING_CORRECTION_REASON", "Correction reason is required");
        }

        UUID tenantId = TenantContext.requireTenantId();
        MeterReadingEntity reading = readingRepository
                .findByTenantIdAndId(tenantId, readingId)
                .orElseThrow(() -> new MeterReadingNotFoundException(readingId));

        String nextUnit = effectiveUnit != null ? effectiveUnit : reading.getReadingUnit();
        String nextVersion = calculationVersion != null && !calculationVersion.isBlank()
                ? calculationVersion.trim()
                : "v1-corrected";
        UUID actorId = resolveCurrentUserId();

        MeterReadingCorrectionEntity correction = new MeterReadingCorrectionEntity();
        correction.setTenantId(tenantId);
        correction.setMeterReadingId(reading.getId());
        correction.setOriginalValue(reading.getReadingValue());
        correction.setCorrectedValue(correctedValue);
        correction.setOriginalUnit(reading.getReadingUnit());
        correction.setCorrectedUnit(nextUnit);
        correction.setReason(reason.trim());
        correction.setActorUserId(actorId);
        correction.setCalculationVersion(nextVersion);
        MeterReadingCorrectionEntity savedCorrection = correctionRepository.save(correction);

        reading.setReadingValue(correctedValue);
        reading.setReadingUnit(nextUnit);
        reading.setValidationStatus(STATUS_CORRECTED);
        reading.setCalculationVersion(nextVersion);
        MeterReadingEntity savedReading = readingRepository.save(reading);

        return new CorrectionResult(savedReading, savedCorrection);
    }

    @Transactional(readOnly = true)
    public List<MeterReadingCorrectionEntity> listCorrections(UUID readingId) {
        UUID tenantId = TenantContext.requireTenantId();
        readingRepository
                .findByTenantIdAndId(tenantId, readingId)
                .orElseThrow(() -> new MeterReadingNotFoundException(readingId));
        return correctionRepository.findByTenantIdAndMeterReadingIdOrderByCreatedAtAsc(tenantId, readingId);
    }

    private UUID resolveCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return DEV_PLACEHOLDER;
        }
        return userIdentityApi
                .resolveUserIdFromAuthenticationPrincipal(authentication.getName())
                .orElse(DEV_PLACEHOLDER);
    }

    public record CorrectionResult(MeterReadingEntity reading, MeterReadingCorrectionEntity correction) {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class MeterReadingNotFoundException extends RuntimeException {
        public MeterReadingNotFoundException(UUID readingId) {
            super("Meter reading not found: " + readingId);
        }
    }
}

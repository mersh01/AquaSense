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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class FieldReadingServiceTest {
    private final UUID tenant = UUID.randomUUID();
    private final UUID deviceId = UUID.randomUUID();
    private final String photo = "aquasense-file://" + UUID.randomUUID();
    private final DeviceQueryApi devices = mock(DeviceQueryApi.class);
    private final DeviceTelemetryApi telemetry = mock(DeviceTelemetryApi.class);
    private final FileQueryApi files = mock(FileQueryApi.class);
    private final TenantSettingsQueryApi settings = mock(TenantSettingsQueryApi.class);
    private final MeterReadingRepository readings = mock(MeterReadingRepository.class);
    private final ManualMeterReadingSubmissionRepository submissions = mock(ManualMeterReadingSubmissionRepository.class);
    private final FieldReadingService service = new FieldReadingService(new ManualMeterReadingService(
            devices, telemetry, files, settings, new TelemetryMessageValidator(),
            readings, submissions, mock(UserIdentityApi.class)));

    @BeforeEach
    void setUp() {
        TenantContext.setTenantId(tenant);
        when(devices.findById(tenant, deviceId)).thenReturn(
                Optional.of(new DeviceQueryApi.DeviceRef(deviceId, "meter", "ACTIVE", null)));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void preservesEvidenceAndManualApprovalPolicy(boolean approvalRequired) {
        when(telemetry.findActiveInstallationId(tenant, deviceId)).thenReturn(Optional.of(UUID.randomUUID()));
        when(settings.resolveManualReadingsRequireApproval(tenant)).thenReturn(approvalRequired);
        when(readings.save(any(MeterReadingEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(submissions.save(any(ManualMeterReadingSubmissionEntity.class))).thenAnswer(call -> call.getArgument(0));
        String status = service.submit(deviceId, BigDecimal.TEN, Instant.EPOCH, photo,
                "Register", BigDecimal.ONE, BigDecimal.ZERO);
        assertThat(status).isEqualTo(approvalRequired ? "PENDING" : "APPROVED");
        verify(files).assertReadableStorageUri(tenant, photo);
        verify(readings).save(argThat(r -> "m3".equals(r.getReadingUnit())
                && (approvalRequired ? "PENDING" : "VALIDATED").equals(r.getValidationStatus())));
        verify(submissions).save(argThat(s -> "GPS: 1, 0\nRegister".equals(s.getEvidenceNotes())));
        verify(telemetry, times(approvalRequired ? 0 : 1))
                .recordSuccessfulCommunication(eq(tenant), eq(deviceId), any());
    }

    @Test
    void refusesUninstalledMetersAndExternalEvidence() {
        assertThatThrownBy(() -> service.submit(deviceId, BigDecimal.ONE, Instant.EPOCH,
                "https://example.test/photo", null, BigDecimal.ZERO, BigDecimal.ZERO))
                .isInstanceOf(InvalidTelemetryException.class);
        assertThatThrownBy(() -> service.submit(deviceId, BigDecimal.ONE, Instant.EPOCH,
                photo, null, BigDecimal.ZERO, BigDecimal.ZERO))
                .isInstanceOf(ManualMeterReadingService.ManualReadingStateException.class);
        verifyNoInteractions(readings, submissions);
        verify(telemetry, never()).recordSuccessfulCommunication(any(), any(), any());
    }
}

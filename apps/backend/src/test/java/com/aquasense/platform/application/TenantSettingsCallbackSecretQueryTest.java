package com.aquasense.platform.application;

import com.aquasense.platform.infrastructure.TenantSettingsEntity;
import com.aquasense.platform.infrastructure.TenantSettingsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TenantSettingsCallbackSecretQueryTest {

    @Mock
    private TenantSettingsRepository tenantSettingsRepository;

    @Mock
    private TenantSettingsInitializationService initializationService;

    @InjectMocks
    private TenantSettingsQueryService tenantSettingsQueryService;

    @Test
    void configuredCallbackSecretLookupDoesNotSeedDefaults() {
        UUID tenantId = UUID.randomUUID();
        TenantSettingsEntity entity = new TenantSettingsEntity();
        entity.setSettingValue(Map.of("paymentSandboxCallbackSecret", "sandbox-secret-min16"));
        when(tenantSettingsRepository.findByTenantIdAndSettingKey(tenantId, TenantSettingsDefaults.KEY_GENERAL))
                .thenReturn(Optional.of(entity));

        assertThat(tenantSettingsQueryService.findPaymentSandboxCallbackSecretConfigured(tenantId))
                .isEqualTo("sandbox-secret-min16");
        verify(initializationService, never()).initializeForTenant(tenantId);
    }
}
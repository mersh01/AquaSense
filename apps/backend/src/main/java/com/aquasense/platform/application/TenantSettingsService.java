package com.aquasense.platform.application;

import com.aquasense.platform.infrastructure.TenantSettingsEntity;
import com.aquasense.platform.infrastructure.TenantSettingsRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TenantSettingsService {

    private final TenantSettingsRepository tenantSettingsRepository;
    private final TenantSettingsInitializationService initializationService;

    public TenantSettingsService(
            TenantSettingsRepository tenantSettingsRepository,
            TenantSettingsInitializationService initializationService) {
        this.tenantSettingsRepository = tenantSettingsRepository;
        this.initializationService = initializationService;
    }

    @Transactional(readOnly = true)
    public Map<String, Map<String, Object>> getSettingsForCurrentTenant() {
        UUID tenantId = TenantContext.requireTenantId();
        ensureInitialized(tenantId);
        return toSettingsMap(tenantSettingsRepository.findByTenantIdOrderBySettingKeyAsc(tenantId));
    }

    @Transactional
    public Map<String, Map<String, Object>> patchSettingsForCurrentTenant(Map<String, Map<String, Object>> updates) {
        UUID tenantId = TenantContext.requireTenantId();
        ensureInitialized(tenantId);
        for (Map.Entry<String, Map<String, Object>> entry : updates.entrySet()) {
            validateSettingKey(entry.getKey());
            if (TenantSettingsDefaults.KEY_QUOTAS.equals(entry.getKey())) {
                throw new TenantSettingsPolicyException("Workload quotas are managed by platform operators");
            }
            TenantSettingsEntity entity = tenantSettingsRepository
                    .findByTenantIdAndSettingKey(tenantId, entry.getKey())
                    .orElseGet(() -> {
                        TenantSettingsEntity created = new TenantSettingsEntity();
                        created.setTenantId(tenantId);
                        created.setSettingKey(entry.getKey());
                        return created;
                    });
            entity.setSettingValue(entry.getValue() != null ? entry.getValue() : Map.of());
            tenantSettingsRepository.save(entity);
        }
        return toSettingsMap(tenantSettingsRepository.findByTenantIdOrderBySettingKeyAsc(tenantId));
    }

    private void ensureInitialized(UUID tenantId) {
        List<TenantSettingsEntity> existing = tenantSettingsRepository.findByTenantIdOrderBySettingKeyAsc(tenantId);
        if (existing.size() < TenantSettingsDefaults.approvedDefaults().size()) {
            initializationService.initializeForTenant(tenantId);
        }
    }

    private static Map<String, Map<String, Object>> toSettingsMap(List<TenantSettingsEntity> entities) {
        Map<String, Map<String, Object>> settings = new LinkedHashMap<>();
        for (TenantSettingsEntity entity : entities) {
            settings.put(entity.getSettingKey(), Map.copyOf(entity.getSettingValue()));
        }
        return settings;
    }

    private static void validateSettingKey(String key) {
        if (key == null || key.isBlank() || key.length() > 150) {
            throw new IllegalArgumentException("Invalid setting key");
        }
    }
}
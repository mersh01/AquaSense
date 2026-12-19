package com.aquasense.platform.application;

import com.aquasense.platform.infrastructure.TenantSettingsEntity;
import com.aquasense.platform.infrastructure.TenantSettingsRepository;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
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

    @Transactional
    public Map<String, Map<String, Object>> getSettingsForCurrentTenant() {
        UUID tenantId = TenantContext.requireTenantId();
        return toSettingsMap(ensureInitialized(tenantId,
                tenantSettingsRepository.findByTenantIdOrderBySettingKeyAsc(tenantId)));
    }

    @Transactional
    public Map<String, Map<String, Object>> patchSettingsForCurrentTenant(Map<String, Map<String, Object>> updates) {
        UUID tenantId = TenantContext.requireTenantId();
        // Lock before reading the JSON sections so concurrent edits to different fields compose.
        var existing = ensureInitialized(tenantId,
                tenantSettingsRepository.findForUpdateByTenantIdOrderBySettingKeyAsc(tenantId));
        Map<String, TenantSettingsEntity> sections = new LinkedHashMap<>();
        existing.forEach(entity -> sections.put(entity.getSettingKey(), entity));
        for (Map.Entry<String, Map<String, Object>> entry : updates.entrySet()) {
            validateSettingKey(entry.getKey());
            if (TenantSettingsDefaults.KEY_QUOTAS.equals(entry.getKey())) {
                throw new TenantSettingsPolicyException("Workload quotas are managed by platform operators");
            }
            if (entry.getValue() == null) {
                throw new TenantSettingsPolicyException("A settings section must be an object");
            }
            TenantSettingsEntity entity = sections.get(entry.getKey());
            if (entity == null) {
                entity = new TenantSettingsEntity();
                entity.setTenantId(tenantId);
                entity.setSettingKey(entry.getKey());
            }
            var merged = new LinkedHashMap<>(entity.getSettingValue());
            merged.putAll(entry.getValue());
            entity.setSettingValue(merged);
            tenantSettingsRepository.save(entity);
        }
        return toSettingsMap(tenantSettingsRepository.findByTenantIdOrderBySettingKeyAsc(tenantId));
    }

    private List<TenantSettingsEntity> ensureInitialized(UUID tenantId, List<TenantSettingsEntity> existing) {
        var keys = existing.stream().map(TenantSettingsEntity::getSettingKey).toList();
        if (keys.containsAll(TenantSettingsDefaults.approvedDefaults().keySet())) return existing;
        initializationService.initializeForTenant(tenantId);
        return tenantSettingsRepository.findByTenantIdOrderBySettingKeyAsc(tenantId);
    }

    private static Map<String, Map<String, Object>> toSettingsMap(List<TenantSettingsEntity> entities) {
        Map<String, Map<String, Object>> settings = new LinkedHashMap<>();
        for (TenantSettingsEntity entity : entities) {
            settings.put(entity.getSettingKey(), publicValues(entity.getSettingValue()));
        }
        return settings;
    }

    static Map<String, Object> publicValues(Map<String, Object> stored) {
        var visible = new LinkedHashMap<>(stored);
        visible.remove("paymentSandboxCallbackSecret");
        // Unlimited quotas are explicit nulls, which Map.copyOf rejects.
        return Collections.unmodifiableMap(visible);
    }

    private static void validateSettingKey(String key) {
        if (key == null || key.isBlank() || key.length() > 150) {
            throw new IllegalArgumentException("Invalid setting key");
        }
    }
}
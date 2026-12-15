package com.aquasense.platform.application;

import com.aquasense.platform.infrastructure.TenantSettingsEntity;
import com.aquasense.platform.infrastructure.TenantSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class TenantSettingsInitializationService {

    private final TenantSettingsRepository tenantSettingsRepository;

    public TenantSettingsInitializationService(TenantSettingsRepository tenantSettingsRepository) {
        this.tenantSettingsRepository = tenantSettingsRepository;
    }

    @Transactional
    public void initializeForTenant(UUID tenantId) {
        for (Map.Entry<String, Map<String, Object>> entry : TenantSettingsDefaults.approvedDefaults().entrySet()) {
            if (tenantSettingsRepository.findByTenantIdAndSettingKey(tenantId, entry.getKey()).isPresent()) {
                continue;
            }
            TenantSettingsEntity entity = new TenantSettingsEntity();
            entity.setTenantId(tenantId);
            entity.setSettingKey(entry.getKey());
            entity.setSettingValue(entry.getValue());
            tenantSettingsRepository.save(entity);
        }
    }
}
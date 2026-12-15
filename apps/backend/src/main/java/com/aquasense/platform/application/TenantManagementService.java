package com.aquasense.platform.application;

import com.aquasense.platform.api.TenantStatus;
import com.aquasense.platform.infrastructure.TenantEntity;
import com.aquasense.platform.infrastructure.TenantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class TenantManagementService {

    private final TenantRepository tenantRepository;
    private final TenantSettingsInitializationService settingsInitializationService;

    public TenantManagementService(
            TenantRepository tenantRepository,
            TenantSettingsInitializationService settingsInitializationService) {
        this.tenantRepository = tenantRepository;
        this.settingsInitializationService = settingsInitializationService;
    }

    public TenantEntity create(String name, String code, String timezone, String currencyCode) {
        if (tenantRepository.existsByCode(code)) {
            throw new DuplicateTenantCodeException(code);
        }
        TenantEntity entity = new TenantEntity();
        entity.setName(name);
        entity.setCode(code);
        entity.setTimezone(timezone);
        entity.setCurrencyCode(currencyCode.toUpperCase());
        entity.setStatus(TenantStatus.ACTIVE);
        TenantEntity saved = tenantRepository.save(entity);
        settingsInitializationService.initializeForTenant(saved.getId());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<TenantEntity> list() {
        return tenantRepository.findAll();
    }

    @Transactional(readOnly = true)
    public TenantEntity get(UUID id) {
        return tenantRepository.findById(id).orElseThrow(() -> new TenantNotFoundException(id));
    }

    public TenantEntity update(UUID id, String name, String contactEmail, String contactPhone) {
        TenantEntity entity = get(id);
        entity.setName(name);
        entity.setContactEmail(contactEmail);
        entity.setContactPhone(contactPhone);
        return entity;
    }

    public TenantEntity suspend(UUID id) {
        TenantEntity entity = get(id);
        entity.setStatus(TenantStatus.SUSPENDED);
        return entity;
    }

    public TenantEntity activate(UUID id) {
        TenantEntity entity = get(id);
        entity.setStatus(TenantStatus.ACTIVE);
        return entity;
    }
}
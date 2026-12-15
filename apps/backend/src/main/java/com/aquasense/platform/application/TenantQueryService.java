package com.aquasense.platform.application;

import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.platform.api.TenantStatus;
import com.aquasense.platform.infrastructure.TenantEntity;
import com.aquasense.platform.infrastructure.TenantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class TenantQueryService implements TenantQueryApi {

    private final TenantRepository tenantRepository;

    public TenantQueryService(TenantRepository tenantRepository) {
        this.tenantRepository = tenantRepository;
    }

    public TenantStatus getStatus(UUID tenantId) {
        return tenantRepository.findById(tenantId)
                .map(TenantEntity::getStatus)
                .orElseThrow(() -> new TenantNotFoundException(tenantId));
    }

    public boolean exists(UUID tenantId) {
        return tenantRepository.existsById(tenantId);
    }
}
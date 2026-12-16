package com.aquasense.platform.application;

import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.platform.api.TenantStatus;
import com.aquasense.platform.infrastructure.TenantEntity;
import com.aquasense.platform.infrastructure.TenantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aquasense.platform.api.TenantSummary;

import java.util.Collection;
import java.util.List;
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

    @Override
    public String getTimezone(UUID tenantId) {
        return tenantRepository.findById(tenantId)
                .map(TenantEntity::getTimezone)
                .orElseThrow(() -> new TenantNotFoundException(tenantId));
    }

    @Override
    public String getCurrencyCode(UUID tenantId) {
        return tenantRepository.findById(tenantId)
                .map(TenantEntity::getCurrencyCode)
                .orElseThrow(() -> new TenantNotFoundException(tenantId));
    }

    @Override
    public List<TenantSummary> findSummariesByIds(Collection<UUID> tenantIds) {
        if (tenantIds == null || tenantIds.isEmpty()) {
            return List.of();
        }
        return tenantRepository.findAllById(tenantIds).stream()
                .map(entity -> new TenantSummary(
                        entity.getId(), entity.getName(), entity.getCode(), entity.getStatus()))
                .toList();
    }

    @Override
    public List<TenantSummary> listActiveNationalReportingParticipants() {
        return tenantRepository.findByStatusAndNationalReportingParticipantTrue(TenantStatus.ACTIVE).stream()
                .map(entity -> new TenantSummary(
                        entity.getId(), entity.getName(), entity.getCode(), entity.getStatus()))
                .toList();
    }
}
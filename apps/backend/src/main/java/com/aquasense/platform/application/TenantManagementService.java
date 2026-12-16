package com.aquasense.platform.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.shared.events.TenantCreatedEvent;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import org.springframework.context.ApplicationEventPublisher;
import com.aquasense.platform.api.TenantStatus;
import com.aquasense.platform.infrastructure.TenantEntity;
import com.aquasense.platform.infrastructure.TenantRepository;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class TenantManagementService {

    private final TenantRepository tenantRepository;
    private final TenantSettingsInitializationService settingsInitializationService;
    private final AuditRecordingApi auditRecordingApi;
    private final ApplicationEventPublisher eventPublisher;
    private final TenantDatabaseSynchronization tenantDatabaseSynchronization;
    private final PlatformTenantLifecycleProperties lifecycleProperties;
    private final PlatformTenantLifecycleService lifecycleService;

    public TenantManagementService(
            TenantRepository tenantRepository,
            TenantSettingsInitializationService settingsInitializationService,
            AuditRecordingApi auditRecordingApi,
            ApplicationEventPublisher eventPublisher,
            TenantDatabaseSynchronization tenantDatabaseSynchronization,
            PlatformTenantLifecycleProperties lifecycleProperties,
            @Lazy PlatformTenantLifecycleService lifecycleService) {
        this.tenantRepository = tenantRepository;
        this.settingsInitializationService = settingsInitializationService;
        this.auditRecordingApi = auditRecordingApi;
        this.eventPublisher = eventPublisher;
        this.tenantDatabaseSynchronization = tenantDatabaseSynchronization;
        this.lifecycleProperties = lifecycleProperties;
        this.lifecycleService = lifecycleService;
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
        tenantDatabaseSynchronization.setLocalTenant(saved.getId());
        settingsInitializationService.initializeForTenant(saved.getId());
        eventPublisher.publishEvent(new TenantCreatedEvent(saved.getId()));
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

    public TenantEntity suspend(UUID id, String requestedByPrincipal) {
        if (lifecycleProperties.isRequiresApproval()) {
            lifecycleService.requestSuspend(id, requestedByPrincipal);
            return get(id);
        }
        return suspendImmediate(id);
    }

    public TenantEntity activate(UUID id, String requestedByPrincipal) {
        if (lifecycleProperties.isRequiresApproval()) {
            lifecycleService.requestActivate(id, requestedByPrincipal);
            return get(id);
        }
        return activateImmediate(id);
    }

    public TenantEntity suspendImmediate(UUID id) {
        TenantEntity entity = get(id);
        TenantStatus previous = entity.getStatus();
        entity.setStatus(TenantStatus.SUSPENDED);
        auditRecordingApi.recordPlatformAction(
                "TENANT_SUSPENDED",
                "TENANT",
                id,
                Map.of("status", previous.name()),
                Map.of("status", TenantStatus.SUSPENDED.name()));
        return entity;
    }

    public TenantEntity activateImmediate(UUID id) {
        TenantEntity entity = get(id);
        TenantStatus previous = entity.getStatus();
        entity.setStatus(TenantStatus.ACTIVE);
        auditRecordingApi.recordPlatformAction(
                "TENANT_ACTIVATED",
                "TENANT",
                id,
                Map.of("status", previous.name()),
                Map.of("status", TenantStatus.ACTIVE.name()));
        return entity;
    }

    public TenantEntity setNationalReportingParticipant(UUID id, boolean participant) {
        TenantEntity entity = get(id);
        boolean previous = entity.isNationalReportingParticipant();
        if (previous == participant) {
            return entity;
        }
        entity.setNationalReportingParticipant(participant);
        auditRecordingApi.recordPlatformAction(
                "TENANT_NATIONAL_REPORTING_PARTICIPATION_UPDATED",
                "TENANT",
                id,
                Map.of("nationalReportingParticipant", previous),
                Map.of("nationalReportingParticipant", participant));
        return tenantRepository.save(entity);
    }
}
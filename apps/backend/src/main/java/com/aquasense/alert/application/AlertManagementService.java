package com.aquasense.alert.application;

import com.aquasense.alert.api.AlertRaisingApi;
import com.aquasense.alert.application.AlertExceptions.AlertNotFoundException;
import com.aquasense.alert.application.AlertExceptions.InvalidAlertAssigneeException;
import com.aquasense.alert.application.AlertExceptions.InvalidAlertTargetException;
import com.aquasense.alert.application.AlertExceptions.InvalidAlertTransitionException;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceInstallLocationApi;
import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.alert.infrastructure.AlertEntity;
import com.aquasense.alert.infrastructure.AlertHistoryEntity;
import com.aquasense.alert.infrastructure.AlertHistoryRepository;
import com.aquasense.alert.infrastructure.AlertRepository;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.identity.api.RecipientLanguageApi;
import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.translation.api.MessageCatalogApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class AlertManagementService implements AlertRaisingApi {

    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_ACKNOWLEDGED = "ACKNOWLEDGED";
    public static final String STATUS_ESCALATED = "ESCALATED";
    public static final String STATUS_RESOLVED = "RESOLVED";

    private static final UUID DEV_PLACEHOLDER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final AlertRepository alertRepository;
    private final AlertHistoryRepository historyRepository;
    private final OrganizationUnitAccessEvaluator orgAccessEvaluator;
    private final TenantMembershipApi tenantMembershipApi;
    private final UserIdentityApi userIdentityApi;
    private final DeviceQueryApi deviceQueryApi;
    private final DeviceInstallLocationApi deviceInstallLocationApi;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final MessageCatalogApi messageCatalogApi;
    private final RecipientLanguageApi recipientLanguageApi;

    public AlertManagementService(
            AlertRepository alertRepository,
            AlertHistoryRepository historyRepository,
            OrganizationUnitAccessEvaluator orgAccessEvaluator,
            TenantMembershipApi tenantMembershipApi,
            UserIdentityApi userIdentityApi,
            DeviceQueryApi deviceQueryApi,
            DeviceInstallLocationApi deviceInstallLocationApi,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            MessageCatalogApi messageCatalogApi,
            RecipientLanguageApi recipientLanguageApi) {
        this.alertRepository = alertRepository;
        this.historyRepository = historyRepository;
        this.orgAccessEvaluator = orgAccessEvaluator;
        this.tenantMembershipApi = tenantMembershipApi;
        this.userIdentityApi = userIdentityApi;
        this.deviceQueryApi = deviceQueryApi;
        this.deviceInstallLocationApi = deviceInstallLocationApi;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.messageCatalogApi = messageCatalogApi;
        this.recipientLanguageApi = recipientLanguageApi;
    }

    public record AlertTarget(UUID organizationUnitId, String sourceType, UUID sourceId) {}

    @Transactional(readOnly = true)
    public AlertTarget resolveRaiseTarget(
            UUID organizationUnitId, UUID deviceId, UUID serviceConnectionId, String sourceType, UUID sourceId) {
        if (deviceId != null && serviceConnectionId != null) {
            throw new InvalidAlertTargetException("Choose a device or a connection, not both");
        }
        UUID tenantId = TenantContext.requireTenantId();
        if (deviceId != null) {
            deviceQueryApi.findById(tenantId, deviceId)
                    .orElseThrow(() -> new InvalidAlertTargetException("Device not found"));
            UUID deviceOrg = deviceInstallLocationApi.findMapSyncContext(tenantId, deviceId)
                    .map(DeviceInstallLocationApi.DeviceMapSyncContext::organizationUnitId)
                    .orElse(null);
            UUID org = organizationUnitId != null ? organizationUnitId : deviceOrg;
            if (organizationUnitId != null && deviceOrg != null && !organizationUnitId.equals(deviceOrg)) {
                throw new InvalidAlertTargetException("Device does not belong to the selected organization unit");
            }
            return new AlertTarget(org, "DEVICE", deviceId);
        }
        if (serviceConnectionId != null) {
            ServiceConnectionQueryApi.ServiceConnectionRef connection = serviceConnectionQueryApi
                    .findConnection(tenantId, serviceConnectionId)
                    .orElseThrow(() -> new InvalidAlertTargetException("Service connection not found"));
            UUID org = organizationUnitId != null ? organizationUnitId : connection.organizationUnitId();
            if (organizationUnitId != null && !organizationUnitId.equals(connection.organizationUnitId())) {
                throw new InvalidAlertTargetException("Connection does not belong to the selected organization unit");
            }
            return new AlertTarget(org, "SERVICE_CONNECTION", serviceConnectionId);
        }
        return new AlertTarget(organizationUnitId, sourceType, sourceId);
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> sourceLabels(Collection<AlertEntity> alerts) {
        UUID tenantId = TenantContext.requireTenantId();
        Map<UUID, String> labels = new HashMap<>();
        List<UUID> connectionIds = alerts.stream()
                .filter(alert -> "SERVICE_CONNECTION".equals(alert.getSourceType()) && alert.getSourceId() != null)
                .map(AlertEntity::getSourceId)
                .distinct()
                .toList();
        Map<UUID, String> connectionNumbers = connectionIds.isEmpty()
                ? Map.of()
                : serviceConnectionQueryApi.connectionNumbers(tenantId, connectionIds);
        for (AlertEntity alert : alerts) {
            if (alert.getSourceId() == null || alert.getSourceType() == null) {
                continue;
            }
            if ("DEVICE".equals(alert.getSourceType())) {
                deviceQueryApi.findSerialByDeviceId(tenantId, alert.getSourceId())
                        .map(DeviceQueryApi.DeviceSerialRef::serialNumber)
                        .ifPresent(serial -> labels.put(alert.getId(), serial));
            } else if ("SERVICE_CONNECTION".equals(alert.getSourceType())) {
                String number = connectionNumbers.get(alert.getSourceId());
                if (number != null) {
                    labels.put(alert.getId(), number);
                }
            }
        }
        return labels;
    }

    @Transactional
    public RaiseResult raiseOrDeduplicateEntity(
            UUID organizationUnitId,
            String alertType,
            String severity,
            String dedupeKey,
            String title,
            String description,
            String sourceType,
            UUID sourceId) {
        return raiseOrDeduplicateEntity(
                organizationUnitId,
                alertType,
                severity,
                dedupeKey,
                title,
                description,
                sourceType,
                sourceId,
                null,
                null,
                null);
    }

    @Transactional
    public RaiseResult raiseOrDeduplicateEntity(
            UUID organizationUnitId,
            String alertType,
            String severity,
            String dedupeKey,
            String title,
            String description,
            String sourceType,
            UUID sourceId,
            String titleKey,
            String descriptionKey,
            Map<String, Object> messageParams) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID actorId = resolveCurrentUserId();
        if (organizationUnitId != null) {
            orgAccessEvaluator.assertCanManage(actorId, tenantId, organizationUnitId);
        }
        String normalizedKey = dedupeKey != null && !dedupeKey.isBlank() ? dedupeKey.trim() : null;

        if (normalizedKey != null) {
            Optional<AlertEntity> existing =
                    alertRepository.findActiveByTenantIdAndDedupeKey(tenantId, normalizedKey);
            if (existing.isPresent()) {
                AlertEntity alert = existing.get();
                alert.setOccurrenceCount(alert.getOccurrenceCount() + 1);
                alert.setLastOccurredAt(Instant.now());
                AlertEntity saved = alertRepository.save(alert);
                recordHistory(
                        tenantId,
                        saved.getId(),
                        "DEDUPLICATED",
                        saved.getStatus(),
                        saved.getStatus(),
                        actorId,
                        "Repeated event deduplicated (count=" + saved.getOccurrenceCount() + ")");
                return new RaiseResult(saved, true);
            }
        }

        AlertEntity alert = new AlertEntity();
        alert.setTenantId(tenantId);
        alert.setOrganizationUnitId(organizationUnitId);
        alert.setAlertType(alertType.trim().toUpperCase());
        alert.setSeverity(severity.trim().toUpperCase());
        alert.setStatus(STATUS_OPEN);
        alert.setDedupeKey(normalizedKey);
        alert.setTitle(title.trim());
        alert.setDescription(description);
        alert.setTitleKey(titleKey);
        alert.setDescriptionKey(descriptionKey);
        alert.setMessageParams(messageParams);
        alert.setSourceType(sourceType != null && !sourceType.isBlank() ? sourceType.trim().toUpperCase() : null);
        alert.setSourceId(sourceId);
        AlertEntity saved = alertRepository.save(alert);

        recordHistory(tenantId, saved.getId(), "CREATED", null, STATUS_OPEN, actorId, title);
        return new RaiseResult(saved, false);
    }

    @Override
    @Transactional
    public RaisedAlertRef raiseOrDeduplicate(
            UUID organizationUnitId,
            String alertType,
            String severity,
            String dedupeKey,
            String title,
            String description,
            String sourceType,
            UUID sourceId) {
        RaiseResult result = raiseOrDeduplicateEntity(
                organizationUnitId, alertType, severity, dedupeKey, title, description, sourceType, sourceId);
        return new RaisedAlertRef(
                result.alert().getId(),
                result.alert().getStatus(),
                result.alert().getOccurrenceCount(),
                result.deduplicated());
    }

    @Override
    @Transactional
    public RaisedAlertRef raiseOrDeduplicate(
            UUID organizationUnitId,
            String alertType,
            String severity,
            String dedupeKey,
            String title,
            String description,
            String sourceType,
            UUID sourceId,
            String titleKey,
            String descriptionKey,
            Map<String, Object> messageParams) {
        RaiseResult result = raiseOrDeduplicateEntity(
                organizationUnitId,
                alertType,
                severity,
                dedupeKey,
                title,
                description,
                sourceType,
                sourceId,
                titleKey,
                descriptionKey,
                messageParams);
        return new RaisedAlertRef(
                result.alert().getId(),
                result.alert().getStatus(),
                result.alert().getOccurrenceCount(),
                result.deduplicated());
    }

    @Transactional(readOnly = true)
    public LocalizedAlert localize(AlertEntity alert) {
        String language = recipientLanguageApi.forCurrentUser(alert.getTenantId());
        Map<String, ?> params = alert.getMessageParams() == null ? Map.of() : alert.getMessageParams();
        String title = alert.getTitleKey() == null
                ? alert.getTitle()
                : messageCatalogApi.format(alert.getTenantId(), language, alert.getTitleKey(), params);
        String description = alert.getDescriptionKey() == null
                ? alert.getDescription()
                : messageCatalogApi.format(alert.getTenantId(), language, alert.getDescriptionKey(), params);
        return new LocalizedAlert(title, description);
    }

    public record LocalizedAlert(String title, String description) {}


    @Transactional(readOnly = true)
    public Page<AlertEntity> list(String status, String severity, UUID organizationUnitId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        if (organizationUnitId != null) {
            orgAccessEvaluator.assertCanRead(resolveCurrentUserId(), tenantId, organizationUnitId);
        }
        return alertRepository.search(tenantId, status, severity, organizationUnitId, pageable);
    }

    @Transactional(readOnly = true)
    public AlertEntity get(UUID alertId) {
        UUID tenantId = TenantContext.requireTenantId();
        AlertEntity alert = alertRepository
                .findByTenantIdAndId(tenantId, alertId)
                .orElseThrow(() -> new AlertNotFoundException(alertId));
        if (alert.getOrganizationUnitId() != null) {
            orgAccessEvaluator.assertCanRead(resolveCurrentUserId(), tenantId, alert.getOrganizationUnitId());
        }
        return alert;
    }

    @Transactional(readOnly = true)
    public List<AlertHistoryEntity> getHistory(UUID alertId) {
        AlertEntity alert = get(alertId);
        return historyRepository.findByTenantIdAndAlertIdOrderByCreatedAtAsc(alert.getTenantId(), alert.getId());
    }

    @Transactional
    public AlertEntity assign(UUID alertId, UUID assignedToUserId, String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        AlertEntity alert = requireManageableAlert(tenantId, alertId);
        if (!tenantMembershipApi.hasActiveMembership(assignedToUserId, tenantId)) {
            throw new InvalidAlertAssigneeException(assignedToUserId);
        }
        alert.setAssignedToUserId(assignedToUserId);
        AlertEntity saved = alertRepository.save(alert);
        recordHistory(
                tenantId,
                saved.getId(),
                "ASSIGNED",
                saved.getStatus(),
                saved.getStatus(),
                resolveCurrentUserId(),
                notes != null ? notes : "Assigned to " + assignedToUserId);
        return saved;
    }

    @Transactional
    public AlertEntity acknowledge(UUID alertId, String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        AlertEntity alert = requireManageableAlert(tenantId, alertId);
        if (STATUS_RESOLVED.equals(alert.getStatus())) {
            throw new InvalidAlertTransitionException("Cannot acknowledge a resolved alert");
        }
        String previous = alert.getStatus();
        UUID actorId = resolveCurrentUserId();
        if (STATUS_OPEN.equals(previous)) {
            alert.setStatus(STATUS_ACKNOWLEDGED);
        }
        if (alert.getAcknowledgedAt() == null) {
            alert.setAcknowledgedAt(Instant.now());
            alert.setAcknowledgedBy(actorId);
        }
        AlertEntity saved = alertRepository.save(alert);
        recordHistory(tenantId, saved.getId(), "ACKNOWLEDGED", previous, saved.getStatus(), actorId, notes);
        return saved;
    }

    @Transactional
    public AlertEntity escalate(UUID alertId, String notes) {
        UUID tenantId = TenantContext.requireTenantId();
        AlertEntity alert = requireManageableAlert(tenantId, alertId);
        if (STATUS_RESOLVED.equals(alert.getStatus())) {
            throw new InvalidAlertTransitionException("Cannot escalate a resolved alert");
        }
        String previous = alert.getStatus();
        alert.setStatus(STATUS_ESCALATED);
        alert.setEscalatedAt(Instant.now());
        alert.setSeverity(nextSeverity(alert.getSeverity()));
        AlertEntity saved = alertRepository.save(alert);
        recordHistory(
                tenantId, saved.getId(), "ESCALATED", previous, STATUS_ESCALATED, resolveCurrentUserId(), notes);
        return saved;
    }

    @Transactional
    public AlertEntity resolve(UUID alertId, String resolutionNotes) {
        UUID tenantId = TenantContext.requireTenantId();
        AlertEntity alert = requireManageableAlert(tenantId, alertId);
        if (STATUS_RESOLVED.equals(alert.getStatus())) {
            throw new InvalidAlertTransitionException("Alert is already resolved");
        }
        String previous = alert.getStatus();
        UUID actorId = resolveCurrentUserId();
        alert.setStatus(STATUS_RESOLVED);
        alert.setResolvedAt(Instant.now());
        alert.setResolvedBy(actorId);
        alert.setResolutionNotes(resolutionNotes);
        AlertEntity saved = alertRepository.save(alert);
        recordHistory(
                tenantId, saved.getId(), "RESOLVED", previous, STATUS_RESOLVED, actorId, resolutionNotes);
        return saved;
    }

    private AlertEntity requireManageableAlert(UUID tenantId, UUID alertId) {
        AlertEntity alert = alertRepository
                .findByTenantIdAndId(tenantId, alertId)
                .orElseThrow(() -> new AlertNotFoundException(alertId));
        if (alert.getOrganizationUnitId() != null) {
            orgAccessEvaluator.assertCanManage(resolveCurrentUserId(), tenantId, alert.getOrganizationUnitId());
        }
        return alert;
    }

    private void recordHistory(
            UUID tenantId,
            UUID alertId,
            String action,
            String fromStatus,
            String toStatus,
            UUID actorUserId,
            String notes) {
        AlertHistoryEntity entry = new AlertHistoryEntity();
        entry.setTenantId(tenantId);
        entry.setAlertId(alertId);
        entry.setAction(action);
        entry.setFromStatus(fromStatus);
        entry.setToStatus(toStatus);
        entry.setActorUserId(actorUserId);
        entry.setNotes(notes);
        historyRepository.save(entry);
    }

    private UUID resolveCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return DEV_PLACEHOLDER;
        }
        return userIdentityApi
                .resolveUserIdFromAuthentication(authentication)
                .orElse(DEV_PLACEHOLDER);
    }

    private static String nextSeverity(String current) {
        return switch (current) {
            case "LOW" -> "MEDIUM";
            case "MEDIUM" -> "HIGH";
            default -> "CRITICAL";
        };
    }

    public record RaiseResult(AlertEntity alert, boolean deduplicated) {}
}

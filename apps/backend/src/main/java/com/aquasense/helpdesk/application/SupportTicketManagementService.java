package com.aquasense.helpdesk.application;

import com.aquasense.customer.api.CustomerQueryApi;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.helpdesk.infrastructure.SupportTicketEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketRepository;
import com.aquasense.helpdesk.infrastructure.SupportTicketSequenceEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketSequenceRepository;
import com.aquasense.helpdesk.infrastructure.SupportTicketStatusHistoryEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketStatusHistoryRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.platform.api.TenantSettingsQueryApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class SupportTicketManagementService {

    private static final Map<String, Integer> PRIORITY_RANK =
            Map.of("LOW", 1, "NORMAL", 2, "HIGH", 3, "URGENT", 4);

    private final SupportTicketRepository supportTicketRepository;
    private final SupportTicketSequenceRepository sequenceRepository;
    private final SupportTicketStatusHistoryRepository statusHistoryRepository;
    private final CustomerQueryApi customerQueryApi;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final SupportAccessContext supportAccessContext;
    private final SupportTicketAssignmentService supportTicketAssignmentService;
    private final TenantSettingsQueryApi tenantSettingsQueryApi;

    public SupportTicketManagementService(
            SupportTicketRepository supportTicketRepository,
            SupportTicketSequenceRepository sequenceRepository,
            SupportTicketStatusHistoryRepository statusHistoryRepository,
            CustomerQueryApi customerQueryApi,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            SupportAccessContext supportAccessContext,
            SupportTicketAssignmentService supportTicketAssignmentService,
            TenantSettingsQueryApi tenantSettingsQueryApi) {
        this.supportTicketRepository = supportTicketRepository;
        this.sequenceRepository = sequenceRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.customerQueryApi = customerQueryApi;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.supportAccessContext = supportAccessContext;
        this.supportTicketAssignmentService = supportTicketAssignmentService;
        this.tenantSettingsQueryApi = tenantSettingsQueryApi;
    }

    @Transactional(readOnly = true)
    public List<SupportTicketEntity> listSlaOverdue(UUID organizationUnitId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        Instant asOf = Instant.now();
        return supportTicketRepository.findSlaOverdue(tenantId, asOf).stream()
                .filter(ticket -> {
                    if (organizationUnitId == null) {
                        return true;
                    }
                    return organizationUnitId.equals(ticket.getOrganizationUnitId());
                })
                .filter(ticket -> {
                    try {
                        assertOrgReadable(userId, tenantId, ticket.getOrganizationUnitId());
                        return true;
                    } catch (RuntimeException ex) {
                        return false;
                    }
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<SupportTicketEntity> search(
            String status, UUID customerId, UUID organizationUnitId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        if (organizationUnitId != null) {
            assertOrgReadable(userId, tenantId, organizationUnitId);
        }
        return supportTicketRepository.search(tenantId, status, customerId, organizationUnitId, pageable);
    }

    @Transactional(readOnly = true)
    public SupportTicketEntity get(UUID ticketId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        SupportTicketEntity entity = requireTicket(tenantId, ticketId);
        assertOrgReadable(userId, tenantId, entity.getOrganizationUnitId());
        return entity;
    }

    @Transactional(readOnly = true)
    public List<SupportTicketStatusHistoryEntity> statusHistory(UUID ticketId) {
        SupportTicketEntity ticket = get(ticketId);
        return statusHistoryRepository.findByTenantIdAndTicketIdOrderByChangedAtAsc(
                ticket.getTenantId(), ticket.getId());
    }

    @Transactional
    public SupportTicketEntity create(
            UUID customerId,
            UUID serviceConnectionId,
            UUID organizationUnitId,
            String category,
            String subject,
            String description,
            String priority) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        customerQueryApi.requireCustomerInTenant(tenantId, customerId);
        UUID orgUnitId = organizationUnitId;
        if (serviceConnectionId != null) {
            ServiceConnectionQueryApi.ServiceConnectionRef connection = serviceConnectionQueryApi
                    .findConnection(tenantId, serviceConnectionId)
                    .orElseThrow(() -> new InvalidSupportTicketTargetException("Service connection not found"));
            if (!customerId.equals(connection.customerId())) {
                throw new InvalidSupportTicketTargetException("Service connection does not belong to customer");
            }
            orgUnitId = connection.organizationUnitId();
        }
        if (orgUnitId == null) {
            throw new InvalidSupportTicketTargetException("organizationUnitId or serviceConnectionId is required");
        }
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, orgUnitId)) {
            throw new InvalidSupportTicketTargetException("Organization unit not found in tenant");
        }
        unitAccessEvaluator.assertCanManage(userId, tenantId, orgUnitId);
        return persistNewTicket(
                tenantId,
                userId,
                customerId,
                serviceConnectionId,
                orgUnitId,
                category,
                subject,
                description,
                priority);
    }

    @Transactional
    public SupportTicketEntity createForCustomer(
            UUID customerId,
            UUID serviceConnectionId,
            String category,
            String subject,
            String description,
            String priority) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        customerQueryApi.requireCustomerInTenant(tenantId, customerId);
        validateCustomerPriority(priority);
        validatePriority(priority);

        UUID orgUnitId = null;
        if (serviceConnectionId != null) {
            ServiceConnectionQueryApi.ServiceConnectionRef connection = serviceConnectionQueryApi
                    .findConnection(tenantId, serviceConnectionId)
                    .orElseThrow(() -> new InvalidSupportTicketTargetException("Service connection not found"));
            if (!customerId.equals(connection.customerId())) {
                throw new InvalidSupportTicketTargetException("Service connection does not belong to customer");
            }
            orgUnitId = connection.organizationUnitId();
        }
        if (orgUnitId == null) {
            throw new InvalidSupportTicketTargetException("serviceConnectionId is required for customer tickets");
        }
        return persistNewTicket(
                tenantId,
                userId,
                customerId,
                serviceConnectionId,
                orgUnitId,
                category,
                subject,
                description,
                priority);
    }

    @Transactional(readOnly = true)
    public SupportTicketEntity getForCustomer(UUID ticketId, UUID customerId) {
        return requireCustomer(requireTicket(TenantContext.requireTenantId(), ticketId), customerId);
    }

    @Transactional
    SupportTicketEntity lockForCustomer(UUID ticketId, UUID customerId) {
        return requireCustomer(lockTicket(TenantContext.requireTenantId(), ticketId), customerId);
    }

    private SupportTicketEntity requireCustomer(SupportTicketEntity ticket, UUID customerId) {
        if (!ticket.getCustomerId().equals(customerId)) {
            throw new SupportTicketAccessDeniedException();
        }
        return ticket;
    }

    @Transactional(readOnly = true)
    public Page<SupportTicketEntity> searchForCustomer(UUID customerId, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        return supportTicketRepository.search(tenantId, null, customerId, null, pageable);
    }

    private SupportTicketEntity persistNewTicket(
            UUID tenantId,
            UUID userId,
            UUID customerId,
            UUID serviceConnectionId,
            UUID orgUnitId,
            String category,
            String subject,
            String description,
            String priority) {
        validatePriority(priority);
        category = SupportTicketCategories.requireAllowed(category);
        Instant now = Instant.now();
        SupportTicketEntity entity = new SupportTicketEntity();
        entity.setTenantId(tenantId);
        entity.setTicketNumber(nextTicketNumber(tenantId));
        entity.setCustomerId(customerId);
        entity.setServiceConnectionId(serviceConnectionId);
        entity.setOrganizationUnitId(orgUnitId);
        entity.setCategory(category);
        entity.setSubject(subject);
        entity.setDescription(description);
        entity.setPriority(priority);
        entity.setStatus(SupportTicketEntity.STATUS_OPEN);
        entity.setReportedBy(userId);
        applySlaTargets(entity, tenantId, now);
        SupportTicketEntity saved = supportTicketRepository.save(entity);
        recordStatusChange(saved, null, SupportTicketEntity.STATUS_OPEN, "Ticket created");
        return saved;
    }

    @Transactional
    public SupportTicketEntity assign(UUID ticketId, UUID assignedTo) {
        SupportTicketEntity ticket = getForManage(ticketId);
        supportTicketAssignmentService.assertAssignableAgent(
                ticket.getTenantId(), assignedTo, ticket.getOrganizationUnitId());
        ticket.setAssignedTo(assignedTo);
        markFirstResponseIfNeeded(ticket);
        if (SupportTicketEntity.STATUS_OPEN.equals(ticket.getStatus())) {
            updateStatusInternal(ticket, SupportTicketEntity.STATUS_IN_PROGRESS, "Assigned to agent");
        } else {
            supportTicketRepository.save(ticket);
            recordStatusChange(ticket, ticket.getStatus(), ticket.getStatus(), "Assigned to agent");
        }
        return ticket;
    }

    @Transactional
    public SupportTicketEntity updateStatus(UUID ticketId, String newStatus, String notes) {
        SupportTicketEntity ticket = getForManage(ticketId);
        return updateStatusInternal(ticket, newStatus, notes);
    }

    @Transactional
    public SupportTicketEntity escalatePriority(UUID ticketId, String newPriority, String notes) {
        SupportTicketEntity ticket = getForManage(ticketId);
        validatePriority(newPriority);
        int current = PRIORITY_RANK.getOrDefault(ticket.getPriority(), 0);
        int target = PRIORITY_RANK.getOrDefault(newPriority, 0);
        if (target <= current) {
            throw new InvalidSupportTicketPriorityEscalationException(
                    "New priority must be higher than current priority");
        }
        if (SupportTicketEntity.STATUS_CLOSED.equals(ticket.getStatus())
                || SupportTicketEntity.STATUS_RESOLVED.equals(ticket.getStatus())) {
            throw new InvalidSupportTicketPriorityEscalationException("Cannot escalate closed or resolved tickets");
        }
        String previous = ticket.getPriority();
        ticket.setPriority(newPriority);
        SupportTicketEntity saved = supportTicketRepository.save(ticket);
        String detail = notes != null && !notes.isBlank()
                ? notes
                : "Priority escalated from " + previous + " to " + newPriority;
        recordStatusChange(saved, saved.getStatus(), saved.getStatus(), detail);
        return saved;
    }

    private SupportTicketEntity updateStatusInternal(SupportTicketEntity ticket, String newStatus, String notes) {
        String previous = ticket.getStatus();
        if (previous.equals(newStatus)) {
            return ticket;
        }
        validateStatusTransition(previous, newStatus);
        ticket.setStatus(newStatus);
        Instant now = Instant.now();
        if (SupportTicketEntity.STATUS_IN_PROGRESS.equals(newStatus)) {
            markFirstResponseIfNeeded(ticket);
        }
        if (SupportTicketEntity.STATUS_RESOLVED.equals(newStatus)) {
            ticket.setResolvedAt(now);
        }
        if (SupportTicketEntity.STATUS_CLOSED.equals(newStatus)) {
            ticket.setClosedAt(now);
        }
        SupportTicketEntity saved = supportTicketRepository.save(ticket);
        recordStatusChange(saved, previous, newStatus, notes);
        return saved;
    }

    SupportTicketEntity getForManage(UUID ticketId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        SupportTicketEntity ticket = lockTicket(tenantId, ticketId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, ticket.getOrganizationUnitId());
        return ticket;
    }

    private SupportTicketEntity lockTicket(UUID tenantId, UUID ticketId) {
        return supportTicketRepository.findForUpdate(tenantId, ticketId)
                .orElseThrow(() -> new SupportTicketNotFoundException(ticketId));
    }

    private SupportTicketEntity requireTicket(UUID tenantId, UUID ticketId) {
        return supportTicketRepository
                .findByTenantIdAndId(tenantId, ticketId)
                .orElseThrow(() -> new SupportTicketNotFoundException(ticketId));
    }

    private void recordStatusChange(
            SupportTicketEntity ticket, String fromStatus, String toStatus, String notes) {
        UUID userId = supportAccessContext.requireUserId(ticket.getTenantId());
        SupportTicketStatusHistoryEntity history = new SupportTicketStatusHistoryEntity();
        history.setTenantId(ticket.getTenantId());
        history.setTicketId(ticket.getId());
        history.setFromStatus(fromStatus);
        history.setToStatus(toStatus);
        history.setChangedBy(userId);
        history.setNotes(notes);
        statusHistoryRepository.save(history);
    }

    private static void validateStatusTransition(String from, String to) {
        if (SupportTicketEntity.STATUS_CLOSED.equals(from)) {
            throw new InvalidSupportTicketStatusTransitionException(from, to);
        }
        if (SupportTicketEntity.STATUS_RESOLVED.equals(from)
                && !SupportTicketEntity.STATUS_CLOSED.equals(to)
                && !SupportTicketEntity.STATUS_IN_PROGRESS.equals(to)) {
            throw new InvalidSupportTicketStatusTransitionException(from, to);
        }
    }

    private static void validatePriority(String priority) {
        if (!PRIORITY_RANK.containsKey(priority)) {
            throw new IllegalArgumentException("Invalid priority: " + priority);
        }
    }

    private static void validateCustomerPriority(String priority) {
        if (!Set.of("LOW", "NORMAL", "HIGH").contains(priority)) {
            throw new IllegalArgumentException("Invalid customer ticket priority: " + priority);
        }
    }

    private void applySlaTargets(SupportTicketEntity entity, UUID tenantId, Instant createdAt) {
        long responseHours = tenantSettingsQueryApi.resolveSupportResponseTargetHours(tenantId);
        long resolutionHours = tenantSettingsQueryApi.resolveSupportResolutionTargetHours(tenantId);
        entity.setSlaResponseDueAt(createdAt.plus(responseHours, ChronoUnit.HOURS));
        entity.setSlaResolutionDueAt(createdAt.plus(resolutionHours, ChronoUnit.HOURS));
    }

    void markFirstResponseIfNeeded(SupportTicketEntity ticket) {
        if (ticket.getFirstRespondedAt() == null) {
            ticket.setFirstRespondedAt(Instant.now());
        }
    }

    private String nextTicketNumber(UUID tenantId) {
        SupportTicketSequenceEntity sequence = sequenceRepository
                .findForUpdate(tenantId)
                .orElseGet(() -> {
                    SupportTicketSequenceEntity created = new SupportTicketSequenceEntity();
                    created.setTenantId(tenantId);
                    created.setNextValue(1L);
                    return sequenceRepository.save(created);
                });
        long value = sequence.getNextValue();
        sequence.setNextValue(value + 1);
        sequenceRepository.save(sequence);
        return "TKT-" + String.format("%06d", value);
    }

    private void assertOrgReadable(UUID userId, UUID tenantId, UUID organizationUnitId) {
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidSupportTicketTargetException("Organization unit not found in tenant");
        }
        unitAccessEvaluator.assertCanRead(userId, tenantId, organizationUnitId);
    }
}
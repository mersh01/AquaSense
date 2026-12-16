package com.aquasense.helpdesk.application;

import com.aquasense.customer.api.CustomerQueryApi;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.helpdesk.infrastructure.SupportTicketEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketRepository;
import com.aquasense.helpdesk.infrastructure.SupportTicketSequenceEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketSequenceRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class SupportTicketManagementService {

    private final SupportTicketRepository supportTicketRepository;
    private final SupportTicketSequenceRepository sequenceRepository;
    private final CustomerQueryApi customerQueryApi;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final SupportAccessContext supportAccessContext;

    public SupportTicketManagementService(
            SupportTicketRepository supportTicketRepository,
            SupportTicketSequenceRepository sequenceRepository,
            CustomerQueryApi customerQueryApi,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            SupportAccessContext supportAccessContext) {
        this.supportTicketRepository = supportTicketRepository;
        this.sequenceRepository = sequenceRepository;
        this.customerQueryApi = customerQueryApi;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.supportAccessContext = supportAccessContext;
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
        SupportTicketEntity entity = supportTicketRepository
                .findByTenantIdAndId(tenantId, ticketId)
                .orElseThrow(() -> new SupportTicketNotFoundException(ticketId));
        assertOrgReadable(userId, tenantId, entity.getOrganizationUnitId());
        return entity;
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
        return supportTicketRepository.save(entity);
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
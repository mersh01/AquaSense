package com.aquasense.helpdesk.application;

import com.aquasense.customer.api.CustomerUserLinkQueryApi;
import com.aquasense.helpdesk.infrastructure.SupportTicketEntity;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class SupportTicketCustomerService {

    private final CustomerUserLinkQueryApi customerUserLinkQueryApi;
    private final SupportAccessContext supportAccessContext;
    private final SupportTicketManagementService supportTicketManagementService;

    public SupportTicketCustomerService(
            CustomerUserLinkQueryApi customerUserLinkQueryApi,
            SupportAccessContext supportAccessContext,
            SupportTicketManagementService supportTicketManagementService) {
        this.customerUserLinkQueryApi = customerUserLinkQueryApi;
        this.supportAccessContext = supportAccessContext;
        this.supportTicketManagementService = supportTicketManagementService;
    }

    @Transactional(readOnly = true)
    public Page<SupportTicketEntity> list(Pageable pageable) {
        return supportTicketManagementService.searchForCustomer(requireLinkedCustomerId(), pageable);
    }

    @Transactional(readOnly = true)
    public SupportTicketEntity get(UUID ticketId) {
        return supportTicketManagementService.getForCustomer(ticketId, requireLinkedCustomerId());
    }

    @Transactional
    SupportTicketEntity lockForReply(UUID ticketId) {
        return supportTicketManagementService.lockForCustomer(ticketId, requireLinkedCustomerId());
    }

    @Transactional
    public SupportTicketEntity create(
            UUID serviceConnectionId, String category, String subject, String description, String priority) {
        return supportTicketManagementService.createForCustomer(
                requireLinkedCustomerId(), serviceConnectionId, category, subject, description, priority);
    }

    private UUID requireLinkedCustomerId() {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        return customerUserLinkQueryApi
                .findActiveCustomerIdForUser(tenantId, userId)
                .orElseThrow(CustomerPortalNotLinkedException::new);
    }
}
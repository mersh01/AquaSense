package com.aquasense.helpdesk.application;

import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.shared.security.Roles;
import com.aquasense.billing.api.BillingInvoiceQueryApi;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.helpdesk.infrastructure.SupportTicketEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketLinkEntity;
import com.aquasense.helpdesk.infrastructure.SupportTicketLinkRepository;
import com.aquasense.helpdesk.infrastructure.SupportTicketRepository;
import com.aquasense.maintenance.api.MaintenanceWorkOrderQueryApi;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class SupportTicketLinkService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            SupportTicketLinkEntity.TYPE_INVOICE,
            SupportTicketLinkEntity.TYPE_DEVICE,
            SupportTicketLinkEntity.TYPE_WORK_ORDER);

    private static final String PERM_INVOICE_READ = "billing.invoice.read";
    private static final String PERM_DEVICE_READ = "device.read";
    private static final String PERM_WORK_ORDER_READ = "maintenance.workorder.read";

    private final SupportTicketRepository supportTicketRepository;
    private final SupportTicketLinkRepository linkRepository;
    private final BillingInvoiceQueryApi billingInvoiceQueryApi;
    private final DeviceQueryApi deviceQueryApi;
    private final MaintenanceWorkOrderQueryApi maintenanceWorkOrderQueryApi;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final OrganizationUnitAccessEvaluator unitAccessEvaluator;
    private final AuthorizationApi authorizationApi;
    private final SupportAccessContext supportAccessContext;
    private final boolean devTenantAuthorityGrantsPermissions;

    public SupportTicketLinkService(
            SupportTicketRepository supportTicketRepository,
            SupportTicketLinkRepository linkRepository,
            BillingInvoiceQueryApi billingInvoiceQueryApi,
            DeviceQueryApi deviceQueryApi,
            MaintenanceWorkOrderQueryApi maintenanceWorkOrderQueryApi,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            OrganizationHierarchyApi organizationHierarchyApi,
            OrganizationUnitAccessEvaluator unitAccessEvaluator,
            AuthorizationApi authorizationApi,
            SupportAccessContext supportAccessContext,
            @Value("${aquasense.security.dev-users.enabled:false}") boolean devUsersEnabled) {
        this.supportTicketRepository = supportTicketRepository;
        this.linkRepository = linkRepository;
        this.billingInvoiceQueryApi = billingInvoiceQueryApi;
        this.deviceQueryApi = deviceQueryApi;
        this.maintenanceWorkOrderQueryApi = maintenanceWorkOrderQueryApi;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.unitAccessEvaluator = unitAccessEvaluator;
        this.authorizationApi = authorizationApi;
        this.supportAccessContext = supportAccessContext;
        this.devTenantAuthorityGrantsPermissions = devUsersEnabled;
    }

    @Transactional(readOnly = true)
    public List<SupportTicketLinkView> listLinks(UUID ticketId) {
        SupportTicketEntity ticket = getTicketReadable(ticketId);
        UUID tenantId = ticket.getTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        return linkRepository.findByTenantIdAndTicketIdOrderByCreatedAtAsc(tenantId, ticketId).stream()
                .map(link -> toView(userId, tenantId, ticket, link))
                .toList();
    }

    @Transactional
    public SupportTicketLinkView addLink(UUID ticketId, String linkType, UUID linkedEntityId) {
        if (!ALLOWED_TYPES.contains(linkType)) {
            throw new IllegalArgumentException("Invalid link type: " + linkType);
        }
        SupportTicketEntity ticket = getTicketManageable(ticketId);
        UUID tenantId = ticket.getTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        if (linkRepository.existsByTenantIdAndTicketIdAndLinkTypeAndLinkedEntityId(
                tenantId, ticketId, linkType, linkedEntityId)) {
            return linkRepository
                    .findByTenantIdAndTicketIdOrderByCreatedAtAsc(tenantId, ticketId)
                    .stream()
                    .filter(link -> linkType.equals(link.getLinkType())
                            && linkedEntityId.equals(link.getLinkedEntityId()))
                    .findFirst()
                    .map(link -> toView(userId, tenantId, ticket, link))
                    .orElseThrow();
        }
        validateAndAuthorizeTarget(userId, tenantId, ticket, linkType, linkedEntityId);
        SupportTicketLinkEntity link = new SupportTicketLinkEntity();
        link.setTenantId(tenantId);
        link.setTicketId(ticketId);
        link.setLinkType(linkType);
        link.setLinkedEntityId(linkedEntityId);
        link.setCreatedBy(userId);
        SupportTicketLinkEntity saved = linkRepository.save(link);
        return toView(userId, tenantId, ticket, saved);
    }

    @Transactional
    public void removeLink(UUID ticketId, UUID linkId) {
        SupportTicketEntity ticket = getTicketManageable(ticketId);
        SupportTicketLinkEntity link = linkRepository
                .findByTenantIdAndTicketIdAndId(ticket.getTenantId(), ticketId, linkId)
                .orElseThrow(() -> new SupportTicketLinkNotFoundException(linkId));
        linkRepository.delete(link);
    }

    private SupportTicketLinkView toView(
            UUID userId, UUID tenantId, SupportTicketEntity ticket, SupportTicketLinkEntity link) {
        boolean accessible = canViewTargetDetails(userId, tenantId, ticket, link.getLinkType(), link.getLinkedEntityId());
        String displayLabel = null;
        UUID entityId = null;
        if (accessible) {
            entityId = link.getLinkedEntityId();
            displayLabel = resolveDisplayLabel(tenantId, link.getLinkType(), link.getLinkedEntityId());
        }
        return new SupportTicketLinkView(
                link.getId(),
                link.getLinkType(),
                entityId,
                accessible,
                displayLabel,
                link.getCreatedBy(),
                link.getCreatedAt());
    }

    private String resolveDisplayLabel(UUID tenantId, String linkType, UUID entityId) {
        return switch (linkType) {
            case SupportTicketLinkEntity.TYPE_INVOICE ->
                    billingInvoiceQueryApi
                            .findInvoice(tenantId, entityId)
                            .map(BillingInvoiceQueryApi.InvoiceLinkRef::invoiceNumber)
                            .orElse(null);
            case SupportTicketLinkEntity.TYPE_DEVICE ->
                    deviceQueryApi
                            .findById(tenantId, entityId)
                            .map(DeviceQueryApi.DeviceRef::externalDeviceId)
                            .orElse(null);
            case SupportTicketLinkEntity.TYPE_WORK_ORDER -> entityId.toString();
            default -> null;
        };
    }

    private boolean canViewTargetDetails(
            UUID userId, UUID tenantId, SupportTicketEntity ticket, String linkType, UUID entityId) {
        try {
            assertTargetReadable(userId, tenantId, ticket, linkType, entityId);
            return true;
        } catch (SupportTicketAccessDeniedException | UnauthorizedLinkedResourceException ex) {
            return false;
        }
    }

    private void validateAndAuthorizeTarget(
            UUID userId, UUID tenantId, SupportTicketEntity ticket, String linkType, UUID entityId) {
        assertTargetReadable(userId, tenantId, ticket, linkType, entityId);
        assertTicketRelatesToTarget(ticket, tenantId, linkType, entityId);
    }

    private void assertTargetReadable(
            UUID userId, UUID tenantId, SupportTicketEntity ticket, String linkType, UUID entityId) {
        switch (linkType) {
            case SupportTicketLinkEntity.TYPE_INVOICE -> {
                if (!hasTargetPermission(userId, tenantId, PERM_INVOICE_READ)) {
                    throw new UnauthorizedLinkedResourceException("Missing permission to link invoices");
                }
                BillingInvoiceQueryApi.InvoiceLinkRef invoice = billingInvoiceQueryApi
                        .findInvoice(tenantId, entityId)
                        .orElseThrow(() -> new InvalidSupportTicketTargetException("Invoice not found"));
                UUID orgUnitId = resolveConnectionOrg(tenantId, invoice.serviceConnectionId());
                assertOrgReadable(userId, tenantId, orgUnitId);
            }
            case SupportTicketLinkEntity.TYPE_DEVICE -> {
                if (!hasTargetPermission(userId, tenantId, PERM_DEVICE_READ)) {
                    throw new UnauthorizedLinkedResourceException("Missing permission to link devices");
                }
                deviceQueryApi
                        .findById(tenantId, entityId)
                        .orElseThrow(() -> new InvalidSupportTicketTargetException("Device not found"));
            }
            case SupportTicketLinkEntity.TYPE_WORK_ORDER -> {
                if (!hasTargetPermission(userId, tenantId, PERM_WORK_ORDER_READ)) {
                    throw new UnauthorizedLinkedResourceException("Missing permission to link work orders");
                }
                MaintenanceWorkOrderQueryApi.WorkOrderLinkRef workOrder = maintenanceWorkOrderQueryApi
                        .findWorkOrder(tenantId, entityId)
                        .orElseThrow(() -> new InvalidSupportTicketTargetException("Work order not found"));
                assertOrgReadable(userId, tenantId, workOrder.organizationUnitId());
            }
            default -> throw new IllegalArgumentException("Invalid link type: " + linkType);
        }
    }

    private void assertTicketRelatesToTarget(
            SupportTicketEntity ticket, UUID tenantId, String linkType, UUID entityId) {
        switch (linkType) {
            case SupportTicketLinkEntity.TYPE_INVOICE -> {
                BillingInvoiceQueryApi.InvoiceLinkRef invoice = billingInvoiceQueryApi
                        .findInvoice(tenantId, entityId)
                        .orElseThrow();
                if (!ticket.getCustomerId().equals(invoice.customerId())) {
                    throw new InvalidSupportTicketTargetException("Invoice customer does not match ticket customer");
                }
                if (ticket.getServiceConnectionId() != null
                        && !ticket.getServiceConnectionId().equals(invoice.serviceConnectionId())) {
                    throw new InvalidSupportTicketTargetException(
                            "Invoice connection does not match ticket connection");
                }
            }
            case SupportTicketLinkEntity.TYPE_DEVICE -> {
                if (ticket.getServiceConnectionId() != null) {
                    DeviceQueryApi.DeviceRef active = deviceQueryApi.requireActiveDeviceForServiceConnection(
                            tenantId, ticket.getServiceConnectionId());
                    if (!active.id().equals(entityId)) {
                        throw new InvalidSupportTicketTargetException(
                                "Device is not the active meter on the ticket connection");
                    }
                }
            }
            case SupportTicketLinkEntity.TYPE_WORK_ORDER -> {
                MaintenanceWorkOrderQueryApi.WorkOrderLinkRef workOrder = maintenanceWorkOrderQueryApi
                        .findWorkOrder(tenantId, entityId)
                        .orElseThrow();
                if (ticket.getServiceConnectionId() != null
                        && workOrder.serviceConnectionId() != null
                        && !ticket.getServiceConnectionId().equals(workOrder.serviceConnectionId())) {
                    throw new InvalidSupportTicketTargetException(
                            "Work order connection does not match ticket connection");
                }
            }
            default -> { }
        }
    }

    private UUID resolveConnectionOrg(UUID tenantId, UUID serviceConnectionId) {
        return serviceConnectionQueryApi
                .findConnection(tenantId, serviceConnectionId)
                .orElseThrow(() -> new InvalidSupportTicketTargetException("Service connection not found"))
                .organizationUnitId();
    }

    private SupportTicketEntity getTicketReadable(UUID ticketId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        SupportTicketEntity ticket = requireTicket(tenantId, ticketId);
        assertOrgReadable(userId, tenantId, ticket.getOrganizationUnitId());
        return ticket;
    }

    private SupportTicketEntity getTicketManageable(UUID ticketId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = supportAccessContext.requireUserId(tenantId);
        SupportTicketEntity ticket = requireTicket(tenantId, ticketId);
        unitAccessEvaluator.assertCanManage(userId, tenantId, ticket.getOrganizationUnitId());
        return ticket;
    }

    private SupportTicketEntity requireTicket(UUID tenantId, UUID ticketId) {
        return supportTicketRepository
                .findByTenantIdAndId(tenantId, ticketId)
                .orElseThrow(() -> new SupportTicketNotFoundException(ticketId));
    }

    private boolean hasTargetPermission(UUID userId, UUID tenantId, String permissionCode) {
        if (devTenantAuthorityGrantsPermissions && hasDevTenantAuthority(tenantId)) {
            return true;
        }
        return authorizationApi.userHasPermission(userId, tenantId, permissionCode);
    }

    private boolean hasDevTenantAuthority(UUID tenantId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        String expected = Roles.tenantAuthority(tenantId);
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (expected.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private void assertOrgReadable(UUID userId, UUID tenantId, UUID organizationUnitId) {
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidSupportTicketTargetException("Organization unit not found in tenant");
        }
        unitAccessEvaluator.assertCanRead(userId, tenantId, organizationUnitId);
    }

    public record SupportTicketLinkView(
            UUID id,
            String linkType,
            UUID linkedEntityId,
            boolean targetAccessible,
            String displayLabel,
            UUID createdBy,
            Instant createdAt) {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    static class SupportTicketLinkNotFoundException extends RuntimeException {
        SupportTicketLinkNotFoundException(UUID linkId) {
            super("Support ticket link not found: " + linkId);
        }
    }

    @ResponseStatus(HttpStatus.FORBIDDEN)
    static class UnauthorizedLinkedResourceException extends RuntimeException {
        UnauthorizedLinkedResourceException(String message) {
            super(message);
        }
    }
}
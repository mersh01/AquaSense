package com.aquasense.portal.application;

import com.aquasense.billing.api.BillingInvoiceQueryApi;
import com.aquasense.customer.api.CustomerQueryApi;
import com.aquasense.customer.api.CustomerUserLinkQueryApi;
import com.aquasense.customer.api.ServiceConnectionQueryApi;
import com.aquasense.device.api.DeviceQueryApi;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.maintenance.api.MaintenanceCustomerRequestApi;
import com.aquasense.portal.application.CustomerPortalExceptions.CustomerPortalNotLinkedException;
import com.aquasense.portal.application.CustomerPortalExceptions.CustomerPortalResourceNotFoundException;
import com.aquasense.portal.application.CustomerPortalExceptions.InvalidPortalDateRangeException;
import com.aquasense.shared.security.Roles;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.telemetry.api.TelemetryConsumptionQueryApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class CustomerPortalService {

    private static final UUID DEV_PLACEHOLDER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final int DEFAULT_CONSUMPTION_DAYS = 30;

    private final UserIdentityApi userIdentityApi;
    private final CustomerUserLinkQueryApi customerUserLinkQueryApi;
    private final CustomerQueryApi customerQueryApi;
    private final ServiceConnectionQueryApi serviceConnectionQueryApi;
    private final DeviceQueryApi deviceQueryApi;
    private final TelemetryConsumptionQueryApi telemetryConsumptionQueryApi;
    private final BillingInvoiceQueryApi billingInvoiceQueryApi;
    private final MaintenanceCustomerRequestApi maintenanceCustomerRequestApi;

    public CustomerPortalService(
            UserIdentityApi userIdentityApi,
            CustomerUserLinkQueryApi customerUserLinkQueryApi,
            CustomerQueryApi customerQueryApi,
            ServiceConnectionQueryApi serviceConnectionQueryApi,
            DeviceQueryApi deviceQueryApi,
            TelemetryConsumptionQueryApi telemetryConsumptionQueryApi,
            BillingInvoiceQueryApi billingInvoiceQueryApi,
            MaintenanceCustomerRequestApi maintenanceCustomerRequestApi) {
        this.userIdentityApi = userIdentityApi;
        this.customerUserLinkQueryApi = customerUserLinkQueryApi;
        this.customerQueryApi = customerQueryApi;
        this.serviceConnectionQueryApi = serviceConnectionQueryApi;
        this.deviceQueryApi = deviceQueryApi;
        this.telemetryConsumptionQueryApi = telemetryConsumptionQueryApi;
        this.billingInvoiceQueryApi = billingInvoiceQueryApi;
        this.maintenanceCustomerRequestApi = maintenanceCustomerRequestApi;
    }

    @Transactional(readOnly = true)
    public CustomerAccountOverview getAccountOverview() {
        UUID tenantId = TenantContext.requireTenantId();
        UUID customerId = requireLinkedCustomerId(tenantId);
        CustomerQueryApi.CustomerSummaryRef customer = customerQueryApi
                .findCustomerSummary(tenantId, customerId)
                .orElseThrow(() -> new CustomerPortalResourceNotFoundException("Customer", customerId));
        List<CustomerQueryApi.CustomerAccountRef> accounts =
                customerQueryApi.listCustomerAccounts(tenantId, customerId);
        List<ServiceConnectionQueryApi.CustomerConnectionRef> connections =
                serviceConnectionQueryApi.listConnectionsForCustomer(tenantId, customerId);
        return new CustomerAccountOverview(customer, accounts, connections);
    }

    @Transactional(readOnly = true)
    public CustomerConsumptionView getConsumption(
            UUID serviceConnectionId, Instant measuredFrom, Instant measuredTo) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID customerId = requireLinkedCustomerId(tenantId);

        ServiceConnectionQueryApi.ServiceConnectionRef connection = serviceConnectionQueryApi
                .findConnection(tenantId, serviceConnectionId)
                .filter(c -> c.customerId().equals(customerId))
                .orElseThrow(() -> new CustomerPortalResourceNotFoundException(
                        "Service connection", serviceConnectionId));

        Instant effectiveTo = measuredTo != null ? measuredTo : Instant.now();
        Instant effectiveFrom =
                measuredFrom != null ? measuredFrom : effectiveTo.minus(DEFAULT_CONSUMPTION_DAYS, ChronoUnit.DAYS);
        if (!effectiveFrom.isBefore(effectiveTo)) {
            throw new InvalidPortalDateRangeException("measuredFrom must be before measuredTo");
        }

        Optional<DeviceQueryApi.DeviceRef> activeDevice =
                deviceQueryApi.findActiveDeviceForServiceConnection(tenantId, connection.id());
        if (activeDevice.isEmpty()) {
            return new CustomerConsumptionView(
                    connection.id(),
                    null,
                    null,
                    effectiveFrom,
                    effectiveTo,
                    null,
                    BigDecimal.ZERO,
                    BigDecimal.ZERO,
                    0L,
                    0L,
                    false);
        }

        DeviceQueryApi.DeviceRef device = activeDevice.get();
        TelemetryConsumptionQueryApi.BillableConsumptionSnapshot snapshot =
                telemetryConsumptionQueryApi.billableTotalsForDevice(device.id(), effectiveFrom, effectiveTo);
        return new CustomerConsumptionView(
                connection.id(),
                device.id(),
                device.externalDeviceId(),
                snapshot.measuredFrom(),
                snapshot.measuredTo(),
                snapshot.unit(),
                snapshot.billableConsumption(),
                snapshot.excludedAnomalyVolume(),
                snapshot.billableIntervalCount(),
                snapshot.anomalyIntervalCount(),
                true);
    }

    @Transactional(readOnly = true)
    public Page<BillingInvoiceQueryApi.CustomerInvoiceSummary> listIssuedInvoices(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID customerId = requireLinkedCustomerId(tenantId);
        return billingInvoiceQueryApi.listIssuedInvoicesForCustomer(tenantId, customerId, pageable);
    }

    @Transactional(readOnly = true)
    public BillingInvoiceQueryApi.CustomerInvoiceDetail getIssuedInvoice(UUID invoiceId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID customerId = requireLinkedCustomerId(tenantId);
        return billingInvoiceQueryApi
                .findIssuedInvoiceForCustomer(tenantId, customerId, invoiceId)
                .orElseThrow(() -> new CustomerPortalResourceNotFoundException("Invoice", invoiceId));
    }

    @Transactional(readOnly = true)
    public Page<MaintenanceCustomerRequestApi.CustomerServiceRequestRef> listServiceRequests(Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID customerId = requireLinkedCustomerId(tenantId);
        List<UUID> connectionIds = serviceConnectionQueryApi.listConnectionsForCustomer(tenantId, customerId).stream()
                .map(ServiceConnectionQueryApi.CustomerConnectionRef::id)
                .toList();
        return maintenanceCustomerRequestApi.listForConnections(tenantId, connectionIds, pageable);
    }

    @Transactional(readOnly = true)
    public MaintenanceCustomerRequestApi.CustomerServiceRequestRef getServiceRequest(UUID requestId) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID customerId = requireLinkedCustomerId(tenantId);
        List<UUID> connectionIds = serviceConnectionQueryApi.listConnectionsForCustomer(tenantId, customerId).stream()
                .map(ServiceConnectionQueryApi.CustomerConnectionRef::id)
                .toList();
        return maintenanceCustomerRequestApi
                .findForConnections(tenantId, requestId, connectionIds)
                .orElseThrow(() -> new CustomerPortalResourceNotFoundException("Service request", requestId));
    }

    @Transactional
    public MaintenanceCustomerRequestApi.CustomerServiceRequestRef submitServiceRequest(
            UUID serviceConnectionId, String issueType, String description, String priority) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID userId = requireUserId(tenantId);
        UUID customerId = customerUserLinkQueryApi
                .findActiveCustomerIdForUser(tenantId, userId)
                .orElseThrow(CustomerPortalNotLinkedException::new);
        serviceConnectionQueryApi
                .findConnection(tenantId, serviceConnectionId)
                .filter(c -> c.customerId().equals(customerId))
                .orElseThrow(() -> new CustomerPortalResourceNotFoundException(
                        "Service connection", serviceConnectionId));
        return maintenanceCustomerRequestApi.createForConnection(
                tenantId, userId, serviceConnectionId, issueType, description, priority);
    }

    private UUID requireLinkedCustomerId(UUID tenantId) {
        UUID userId = requireUserId(tenantId);
        return customerUserLinkQueryApi
                .findActiveCustomerIdForUser(tenantId, userId)
                .orElseThrow(CustomerPortalNotLinkedException::new);
    }

    private UUID requireUserId(UUID tenantId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalStateException("Authentication required");
        }
        Optional<UUID> resolved =
                userIdentityApi.resolveUserIdFromAuthenticationPrincipal(authentication.getName());
        if (resolved.isPresent()) {
            return resolved.get();
        }
        String expected = Roles.tenantAuthority(tenantId);
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (expected.equals(authority.getAuthority())) {
                return DEV_PLACEHOLDER;
            }
        }
        throw new IllegalStateException("Authenticated user profile required");
    }

    public record CustomerAccountOverview(
            CustomerQueryApi.CustomerSummaryRef customer,
            List<CustomerQueryApi.CustomerAccountRef> accounts,
            List<ServiceConnectionQueryApi.CustomerConnectionRef> connections) {}

    public record CustomerConsumptionView(
            UUID serviceConnectionId,
            UUID deviceId,
            String externalDeviceId,
            Instant measuredFrom,
            Instant measuredTo,
            String unit,
            BigDecimal billableConsumption,
            BigDecimal excludedAnomalyVolume,
            long billableIntervalCount,
            long anomalyIntervalCount,
            boolean hasActiveMeter) {}
}

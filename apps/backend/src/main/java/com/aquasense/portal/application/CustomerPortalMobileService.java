package com.aquasense.portal.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.customer.api.CustomerSelfServiceApi;
import com.aquasense.customer.api.CustomerUserLinkQueryApi;
import com.aquasense.device.api.CustomerMeterInstallationApi;
import com.aquasense.identity.api.UserIdentityApi;
import com.aquasense.payment.api.CustomerPaymentHistoryApi;
import com.aquasense.portal.application.CustomerPortalExceptions.CustomerPortalNotLinkedException;
import com.aquasense.portal.application.CustomerPortalExceptions.CustomerPortalResourceNotFoundException;
import com.aquasense.shared.tenant.TenantContext;
import com.aquasense.telemetry.api.CustomerMeterReadingApi;
import com.aquasense.telemetry.api.TelemetryConsumptionQueryApi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CustomerPortalMobileService {

    private final UserIdentityApi identities;
    private final CustomerUserLinkQueryApi links;
    private final CustomerSelfServiceApi customers;
    private final CustomerMeterInstallationApi installations;
    private final CustomerMeterReadingApi readings;
    private final TelemetryConsumptionQueryApi consumption;
    private final CustomerPaymentHistoryApi payments;
    private final AuditRecordingApi audit;

    public CustomerPortalMobileService(
            UserIdentityApi identities, CustomerUserLinkQueryApi links, CustomerSelfServiceApi customers,
            CustomerMeterInstallationApi installations, CustomerMeterReadingApi readings,
            TelemetryConsumptionQueryApi consumption, CustomerPaymentHistoryApi payments, AuditRecordingApi audit) {
        this.identities = identities;
        this.links = links;
        this.customers = customers;
        this.installations = installations;
        this.readings = readings;
        this.consumption = consumption;
        this.payments = payments;
        this.audit = audit;
    }

    public Page<CustomerPaymentHistoryApi.Payment> payments(Pageable pageable) {
        return payments.history(requireLink().customerId(), pageable);
    }

    public Page<MeterSlot> meters(Pageable pageable) {
        var connections = customers.connections(requireLink().customerId(), pageable);
        var byConnection = installations.activeByConnection(
                connections.stream().map(CustomerSelfServiceApi.Connection::id).toList());
        return connections.map(c -> new MeterSlot(c, byConnection.get(c.id())));
    }

    public MeterUsage usage(UUID connectionId, int days) {
        Instant now = Instant.now();
        Instant ownershipStart = customers.currentOwnershipStart(requireLink().customerId(), connectionId)
                .filter(start -> !start.isAfter(now))
                .orElseThrow(() -> new CustomerPortalResourceNotFoundException("Service connection", connectionId));
        var meter = installations.activeByConnection(List.of(connectionId)).get(connectionId);
        if (meter == null || meter.installedAt().isAfter(now)) {
            throw new CustomerPortalResourceNotFoundException("Meter on connection", connectionId);
        }
        Instant since = ownershipStart.isAfter(meter.installedAt()) ? ownershipStart : meter.installedAt();
        Instant requested = now.minus(days, ChronoUnit.DAYS);
        return new MeterUsage(
                meter.installationId(),
                readings.latest(meter.deviceId(), meter.installationId(), since, now).orElse(null),
                consumption.billableTotalsForDevice(
                        meter.deviceId(), requested.isAfter(since) ? requested : since, now));
    }

    @Transactional
    public void updateContact(String phone, String email, String address) {
        var link = requireLink();
        customers.updateContact(link.customerId(), phone, email, address);
        audit.recordTenantAction(TenantContext.requireTenantId(), link.userId(), "PORTAL_CONTACT_UPDATE",
                "CUSTOMER", link.customerId(), Map.of(),
                Map.of("phoneProvided", phone != null, "emailProvided", email != null, "addressProvided", address != null));
    }

    private Link requireLink() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) throw new CustomerPortalNotLinkedException();
        UUID userId = identities.resolveUserIdFromAuthentication(authentication)
                .orElseThrow(CustomerPortalNotLinkedException::new);
        UUID customerId = links.findActiveCustomerIdForUser(TenantContext.requireTenantId(), userId)
                .orElseThrow(CustomerPortalNotLinkedException::new);
        return new Link(userId, customerId);
    }

    private record Link(UUID userId, UUID customerId) {}

    public record MeterSlot(CustomerSelfServiceApi.Connection connection, CustomerMeterInstallationApi.Meter meter) {}

    public record MeterUsage(
            UUID installationId,
            CustomerMeterReadingApi.Reading latest,
            TelemetryConsumptionQueryApi.BillableConsumptionSnapshot consumption) {}
}

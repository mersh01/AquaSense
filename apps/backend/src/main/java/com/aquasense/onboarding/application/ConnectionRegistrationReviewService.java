package com.aquasense.onboarding.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.customer.api.CustomerQueryApi;
import com.aquasense.customer.api.CustomerUserLinkCommandApi;
import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.identity.api.TenantMembershipCommandApi;
import com.aquasense.onboarding.infrastructure.ConnectionRegistrationApplicationEntity;
import com.aquasense.onboarding.infrastructure.ConnectionRegistrationApplicationRepository;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ConnectionRegistrationReviewService {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_REJECTED = "REJECTED";

    private final ConnectionRegistrationApplicationRepository applications;
    private final TenantMembershipApi membershipApi;
    private final TenantMembershipCommandApi memberships;
    private final CustomerQueryApi customers;
    private final CustomerUserLinkCommandApi customerLinks;
    private final TenantDatabaseSynchronization tenantDb;
    private final AuditRecordingApi audit;

    public ConnectionRegistrationReviewService(
            ConnectionRegistrationApplicationRepository applications,
            TenantMembershipApi membershipApi,
            TenantMembershipCommandApi memberships,
            CustomerQueryApi customers,
            CustomerUserLinkCommandApi customerLinks,
            TenantDatabaseSynchronization tenantDb,
            AuditRecordingApi audit) {
        this.applications = applications;
        this.membershipApi = membershipApi;
        this.memberships = memberships;
        this.customers = customers;
        this.customerLinks = customerLinks;
        this.tenantDb = tenantDb;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ApplicationView> list(UUID tenantId, String status) {
        tenantDb.setLocalTenant(tenantId);
        List<ConnectionRegistrationApplicationEntity> rows =
                status == null || status.isBlank()
                        ? applications.findTop200ByTenantIdOrderByCreatedAtDesc(tenantId)
                        : applications.findTop200ByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, status);
        return rows.stream().map(ApplicationView::from).toList();
    }

    @Transactional
    public ApplicationView approve(UUID tenantId, UUID actorUserId, UUID applicationId, UUID customerId) {
        tenantDb.setLocalTenant(tenantId);
        ConnectionRegistrationApplicationEntity application = requirePending(tenantId, applicationId);
        customers.requireCustomerInTenant(tenantId, customerId);
        if (!membershipApi.hasActiveMembership(application.getUserId(), tenantId)) {
            memberships.grantWithInitialRole(tenantId, application.getUserId(), "CUSTOMER_PORTAL");
        }
        customerLinks.linkPortalUserSelfService(tenantId, customerId, application.getUserId());
        application.setStatus(STATUS_APPROVED);
        application.setReviewedBy(actorUserId);
        application.setReviewedAt(Instant.now());
        applications.save(application);
        audit.recordTenantAction(
                tenantId,
                actorUserId,
                "connection.registration.approve",
                "CONNECTION_REGISTRATION_APPLICATION",
                application.getId(),
                Map.of("status", STATUS_PENDING),
                Map.of("status", STATUS_APPROVED, "customerId", customerId.toString()));
        return ApplicationView.from(application);
    }

    @Transactional
    public ApplicationView reject(UUID tenantId, UUID actorUserId, UUID applicationId) {
        tenantDb.setLocalTenant(tenantId);
        ConnectionRegistrationApplicationEntity application = requirePending(tenantId, applicationId);
        application.setStatus(STATUS_REJECTED);
        application.setReviewedBy(actorUserId);
        application.setReviewedAt(Instant.now());
        applications.save(application);
        audit.recordTenantAction(
                tenantId,
                actorUserId,
                "connection.registration.reject",
                "CONNECTION_REGISTRATION_APPLICATION",
                application.getId(),
                Map.of("status", STATUS_PENDING),
                Map.of("status", STATUS_REJECTED));
        return ApplicationView.from(application);
    }

    private ConnectionRegistrationApplicationEntity requirePending(UUID tenantId, UUID applicationId) {
        ConnectionRegistrationApplicationEntity application = applications
                .findByIdAndTenantId(applicationId, tenantId)
                .orElseThrow(ConnectionRegistrationNotFoundException::new);
        if (!STATUS_PENDING.equals(application.getStatus())) {
            throw new ConnectionRegistrationConflictException();
        }
        return application;
    }

    public record ApplicationView(
            UUID id,
            UUID userId,
            String phoneE164,
            String serviceAddress,
            String notes,
            String status,
            UUID reviewedBy,
            Instant reviewedAt,
            Instant createdAt) {
        static ApplicationView from(ConnectionRegistrationApplicationEntity entity) {
            return new ApplicationView(
                    entity.getId(),
                    entity.getUserId(),
                    entity.getPhoneE164(),
                    entity.getServiceAddress(),
                    entity.getNotes(),
                    entity.getStatus(),
                    entity.getReviewedBy(),
                    entity.getReviewedAt(),
                    entity.getCreatedAt());
        }
    }

    public static class ConnectionRegistrationNotFoundException extends RuntimeException {}

    public static class ConnectionRegistrationConflictException extends RuntimeException {}
}

package com.aquasense.onboarding.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.customer.api.CustomerOnboardingApi;
import com.aquasense.customer.api.CustomerUserLinkCommandApi;
import com.aquasense.identity.api.DuplicateEmailException;
import com.aquasense.identity.api.OnboardingIdentityApi;
import com.aquasense.identity.api.TenantMembershipCommandApi;
import com.aquasense.onboarding.domain.OnboardingRejectedException;
import com.aquasense.onboarding.domain.VerificationPurpose;
import com.aquasense.onboarding.infrastructure.ConnectionRegistrationApplicationEntity;
import com.aquasense.onboarding.infrastructure.ConnectionRegistrationApplicationRepository;
import com.aquasense.onboarding.infrastructure.VerificationChallengeEntity;
import com.aquasense.onboarding.infrastructure.VerificationChallengeRepository;
import com.aquasense.shared.phone.PhoneE164;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CustomerRegistrationService {

    private final OtpChallengeService otp;
    private final KeycloakUserProvisioner keycloak;
    private final OnboardingIdentityApi identity;
    private final TenantMembershipCommandApi memberships;
    private final CustomerOnboardingApi customerOnboarding;
    private final CustomerUserLinkCommandApi customerLinks;
    private final ConnectionRegistrationApplicationRepository applications;
    private final VerificationChallengeRepository challenges;
    private final TenantDatabaseSynchronization tenantDb;
    private final JdbcTemplate jdbc;
    private final AuditRecordingApi audit;
    private final ObjectMapper objectMapper;

    public CustomerRegistrationService(
            OtpChallengeService otp,
            KeycloakUserProvisioner keycloak,
            OnboardingIdentityApi identity,
            TenantMembershipCommandApi memberships,
            CustomerOnboardingApi customerOnboarding,
            CustomerUserLinkCommandApi customerLinks,
            ConnectionRegistrationApplicationRepository applications,
            VerificationChallengeRepository challenges,
            TenantDatabaseSynchronization tenantDb,
            JdbcTemplate jdbc,
            AuditRecordingApi audit,
            ObjectMapper objectMapper) {
        this.otp = otp;
        this.keycloak = keycloak;
        this.identity = identity;
        this.memberships = memberships;
        this.customerOnboarding = customerOnboarding;
        this.customerLinks = customerLinks;
        this.applications = applications;
        this.challenges = challenges;
        this.tenantDb = tenantDb;
        this.jdbc = jdbc;
        this.audit = audit;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<PublicUtilityView> listUtilities() {
        List<PublicUtilityView> active = jdbc.query(
                """
                        SELECT t.id, t.name, t.code
                        FROM tenants t
                        WHERE t.status = 'ACTIVE'
                        ORDER BY t.name
                        """,
                (rs, rowNum) ->
                        new PublicUtilityView(UUID.fromString(rs.getString("id")), rs.getString("name"), rs.getString("code")));
        List<PublicUtilityView> open = new ArrayList<>();
        for (PublicUtilityView utility : active) {
            if (isSelfRegistrationEnabled(utility.tenantId())) {
                open.add(utility);
            }
        }
        return open;
    }

    @Transactional
    public OtpChallengeService.IssuedChallenge startRegistration(UUID tenantId, String phone, String clientKey) {
        assertSelfRegistrationEnabled(tenantId);
        if (identity.isPhoneTaken(PhoneE164.normalize(phone))) {
            throw new OnboardingRejectedException();
        }
        return otp.issue(phone, VerificationPurpose.REGISTER, tenantId, Map.of(), clientKey);
    }

    @Transactional
    public String verifyRegistrationPhone(UUID challengeId, String phone, String code) {
        return otp.verifyAndContinue(challengeId, phone, code, VerificationPurpose.REGISTER);
    }

    @Transactional
    public void completeRegistration(String continuation, String password, String email, String fullName) {
        VerificationChallengeEntity challenge = loadOpenContinuation(continuation, VerificationPurpose.REGISTER);
        char[] secret = password.toCharArray();
        UUID userId;
        try {
            if (email != null && !email.isBlank() && identity.isEmailTaken(email)) {
                throw new OnboardingRejectedException();
            }
            var kc = keycloak.ensureUser(challenge.getPhoneE164(), email, fullName, secret);
            userId = identity
                    .provisionPhoneUser(kc.keycloakUserId(), challenge.getPhoneE164(), email, fullName, true)
                    .userId();
            challenge.setBindingJson(mergeBinding(challenge.getBindingJson(), Map.of("userId", userId.toString(), "passwordSet", true)));
            challenges.save(challenge);
        } catch (DuplicateEmailException ex) {
            throw new OnboardingRejectedException();
        } finally {
            java.util.Arrays.fill(secret, '\0');
        }
    }

    @Transactional
    public OtpChallengeService.IssuedChallenge startAccountLink(
            String registrationContinuation, UUID tenantId, String accountNumber, String clientKey) {
        assertSelfRegistrationEnabled(tenantId);
        VerificationChallengeEntity reg = loadOpenContinuation(registrationContinuation, VerificationPurpose.REGISTER);
        if (reg.getTenantId() == null || !tenantId.equals(reg.getTenantId())) {
            throw new OnboardingRejectedException();
        }
        requirePasswordSet(reg);
        tenantDb.setLocalTenant(tenantId);
        var target = customerOnboarding.findAccountLinkTarget(tenantId, accountNumber).orElseThrow(OnboardingRejectedException::new);
        if (target.customerPhoneE164() == null) {
            throw new OnboardingRejectedException();
        }
        return otp.issue(
                target.customerPhoneE164(),
                VerificationPurpose.CUSTOMER_LINK,
                tenantId,
                Map.of(
                        "customerId", target.customerId().toString(),
                        "registrantUserId", readBinding(reg).path("userId").asText()),
                clientKey);
    }

    @Transactional
    public void completeAccountLink(UUID linkChallengeId, String phoneOnAccount, String code, String registrationContinuation) {
        VerificationChallengeEntity link = challenges.findById(linkChallengeId).orElseThrow(OnboardingRejectedException::new);
        UUID customerId = UUID.fromString(readBinding(link).path("customerId").asText());
        otp.verifyOnly(linkChallengeId, phoneOnAccount, code, VerificationPurpose.CUSTOMER_LINK);
        VerificationChallengeEntity reg = loadOpenContinuation(registrationContinuation, VerificationPurpose.REGISTER);
        UUID tenantId = reg.getTenantId();
        UUID userId = UUID.fromString(readBinding(reg).path("userId").asText());
        tenantDb.setLocalTenant(tenantId);
        memberships.grantWithInitialRole(tenantId, userId, "CUSTOMER_PORTAL");
        customerLinks.linkPortalUserSelfService(tenantId, customerId, userId);
        reg.setConsumedAt(java.time.Instant.now());
        challenges.save(reg);
        audit.recordTenantAction(
                tenantId,
                userId,
                "customer.user.link.self_service",
                "CUSTOMER_USER_LINK",
                customerId,
                Map.of(),
                Map.of("userId", userId));
    }

    @Transactional
    public void submitConnectionApplication(
            String registrationContinuation, UUID tenantId, String serviceAddress, String notes) {
        assertSelfRegistrationEnabled(tenantId);
        VerificationChallengeEntity reg = loadOpenContinuation(registrationContinuation, VerificationPurpose.REGISTER);
        requirePasswordSet(reg);
        if (reg.getTenantId() == null || !tenantId.equals(reg.getTenantId())) {
            throw new OnboardingRejectedException();
        }
        UUID userId = UUID.fromString(readBinding(reg).path("userId").asText());
        tenantDb.setLocalTenant(tenantId);
        ConnectionRegistrationApplicationEntity application = new ConnectionRegistrationApplicationEntity();
        application.setTenantId(tenantId);
        application.setUserId(userId);
        application.setPhoneE164(reg.getPhoneE164());
        application.setServiceAddress(serviceAddress);
        application.setNotes(notes);
        application.setStatus("PENDING");
        applications.save(application);
        reg.setConsumedAt(java.time.Instant.now());
        challenges.save(reg);
        audit.recordTenantAction(
                tenantId,
                userId,
                "connection.registration.apply",
                "CONNECTION_REGISTRATION_APPLICATION",
                application.getId(),
                Map.of(),
                Map.of("status", "PENDING"));
    }

    @Transactional
    public void resetPassword(String phone, String code, UUID challengeId, String newPassword) {
        otp.verifyOnly(challengeId, phone, code, VerificationPurpose.PASSWORD_RESET);
        String normalized = PhoneE164.normalize(phone);
        UUID userId = identity.findUserIdByPhoneE164(normalized).orElseThrow(OnboardingRejectedException::new);
        var kcId = keycloak.findUserIdByUsername(normalized).orElseThrow(OnboardingRejectedException::new);
        char[] secret = newPassword.toCharArray();
        try {
            keycloak.setPassword(kcId, secret);
            keycloak.logoutAllSessions(kcId);
        } finally {
            java.util.Arrays.fill(secret, '\0');
        }
        audit.recordPlatformAction(
                "identity.password.reset",
                "USER",
                userId,
                Map.of(),
                Map.of("method", "sms"));
    }

    @Transactional
    public OtpChallengeService.IssuedChallenge startPasswordReset(String phone, String clientKey) {
        return otp.issue(phone, VerificationPurpose.PASSWORD_RESET, null, Map.of(), clientKey);
    }

    private void assertSelfRegistrationEnabled(UUID tenantId) {
        if (!isSelfRegistrationEnabled(tenantId)) {
            throw new OnboardingRejectedException();
        }
    }

    private boolean isSelfRegistrationEnabled(UUID tenantId) {
        Integer active = jdbc.queryForObject(
                "SELECT COUNT(*) FROM tenants WHERE id = ? AND status = 'ACTIVE'", Integer.class, tenantId);
        if (active == null || active == 0) {
            return false;
        }
        tenantDb.setLocalTenant(tenantId);
        Boolean enabled = jdbc.query(
                """
                        SELECT COALESCE((setting_value ->> 'customerSelfRegistrationEnabled')::boolean, false)
                        FROM tenant_settings
                        WHERE tenant_id = ? AND setting_key = 'general'
                        """,
                ps -> ps.setObject(1, tenantId),
                rs -> rs.next() && rs.getBoolean(1));
        return Boolean.TRUE.equals(enabled);
    }

    private VerificationChallengeEntity loadOpenContinuation(String continuation, VerificationPurpose purpose) {
        VerificationChallengeEntity challenge = challenges
                .findByContinuationSecretAndConsumedAtIsNull(continuation)
                .orElseThrow(OnboardingRejectedException::new);
        if (!purpose.name().equals(challenge.getPurpose())
                || challenge.getVerifiedAt() == null
                || challenge.getExpiresAt().isBefore(java.time.Instant.now())) {
            throw new OnboardingRejectedException();
        }
        return challenge;
    }

    private void requirePasswordSet(VerificationChallengeEntity reg) {
        if (!readBinding(reg).path("passwordSet").asBoolean(false)) {
            throw new OnboardingRejectedException();
        }
    }

    private JsonNode readBinding(VerificationChallengeEntity challenge) {
        return readBindingJson(challenge.getBindingJson());
    }

    private String mergeBinding(String existing, Map<String, Object> updates) {
        try {
            com.fasterxml.jackson.databind.node.ObjectNode objectNode =
                    existing == null || existing.isBlank()
                            ? objectMapper.createObjectNode()
                            : (com.fasterxml.jackson.databind.node.ObjectNode) objectMapper.readTree(existing);
            updates.forEach(objectNode::putPOJO);
            return objectMapper.writeValueAsString(objectNode);
        } catch (Exception ex) {
            throw new OnboardingRejectedException();
        }
    }

    private JsonNode readBindingJson(String json) {
        try {
            if (json == null || json.isBlank()) {
                return objectMapper.createObjectNode();
            }
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            return objectMapper.createObjectNode();
        }
    }

    public record PublicUtilityView(UUID tenantId, String name, String code) {}
}
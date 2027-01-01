package com.aquasense.onboarding.application;

import com.aquasense.audit.api.AuditRecordingApi;
import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.authorization.api.RoleAssignmentCommandApi;
import com.aquasense.identity.api.DuplicateEmailException;
import com.aquasense.identity.api.OnboardingIdentityApi;
import com.aquasense.identity.api.TenantMembershipCommandApi;
import com.aquasense.onboarding.domain.OnboardingRejectedException;
import com.aquasense.identity.api.RecipientLanguageApi;
import com.aquasense.onboarding.domain.VerificationPurpose;
import com.aquasense.translation.api.MessageCatalogApi;
import com.aquasense.onboarding.infrastructure.StaffInvitationEntity;
import com.aquasense.onboarding.infrastructure.StaffInvitationRepository;
import com.aquasense.onboarding.infrastructure.VerificationChallengeEntity;
import com.aquasense.onboarding.infrastructure.VerificationChallengeRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.phone.PhoneE164;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class StaffInvitationService {

    private static final SecureRandom RANDOM = new SecureRandom();

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_REVOKED = "REVOKED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    private final StaffInvitationRepository invitations;
    private final OtpChallengeService otp;
    private final SmsSender smsSender;
    private final KeycloakUserProvisioner keycloak;
    private final OnboardingIdentityApi identity;
    private final TenantMembershipCommandApi memberships;
    private final RoleAssignmentCommandApi roleAssignments;
    private final OrganizationHierarchyApi organizationHierarchy;
    private final OrganizationUnitAccessEvaluator unitAccess;
    private final AuthorizationApi authorization;
    private final TenantDatabaseSynchronization tenantDb;
    private final VerificationChallengeRepository challenges;
    private final AuditRecordingApi audit;
    private final ObjectMapper objectMapper;
    private final MessageCatalogApi messageCatalogApi;
    private final RecipientLanguageApi recipientLanguageApi;
    private final Duration inviteTtl;
    private final String inviteLinkBaseUrl;

    public StaffInvitationService(
            StaffInvitationRepository invitations,
            OtpChallengeService otp,
            SmsSender smsSender,
            KeycloakUserProvisioner keycloak,
            OnboardingIdentityApi identity,
            TenantMembershipCommandApi memberships,
            RoleAssignmentCommandApi roleAssignments,
            OrganizationHierarchyApi organizationHierarchy,
            OrganizationUnitAccessEvaluator unitAccess,
            AuthorizationApi authorization,
            TenantDatabaseSynchronization tenantDb,
            VerificationChallengeRepository challenges,
            AuditRecordingApi audit,
            ObjectMapper objectMapper,
            MessageCatalogApi messageCatalogApi,
            RecipientLanguageApi recipientLanguageApi,
            @Value("${aquasense.onboarding.staff-invite.ttl-days:7}") long inviteTtlDays,
            @Value("${aquasense.onboarding.staff-invite.link-base-url:http://localhost:3000/invite}")
                    String inviteLinkBaseUrl) {
        this.invitations = invitations;
        this.otp = otp;
        this.smsSender = smsSender;
        this.keycloak = keycloak;
        this.identity = identity;
        this.memberships = memberships;
        this.roleAssignments = roleAssignments;
        this.organizationHierarchy = organizationHierarchy;
        this.unitAccess = unitAccess;
        this.authorization = authorization;
        this.tenantDb = tenantDb;
        this.challenges = challenges;
        this.audit = audit;
        this.objectMapper = objectMapper;
        this.messageCatalogApi = messageCatalogApi;
        this.recipientLanguageApi = recipientLanguageApi;
        this.inviteTtl = Duration.ofDays(inviteTtlDays);
        this.inviteLinkBaseUrl = inviteLinkBaseUrl.endsWith("/") ? inviteLinkBaseUrl.substring(0, inviteLinkBaseUrl.length() - 1) : inviteLinkBaseUrl;
    }

    @Transactional(readOnly = true)
    public List<InvitationSummary> listInvitations(UUID tenantId) {
        tenantDb.setLocalTenant(tenantId);
        return invitations.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toSummary)
                .toList();
    }

    @Transactional
    public CreatedInvitation invite(
            UUID tenantId,
            UUID actingUserId,
            String inviteeName,
            String rawPhone,
            UUID organizationUnitId,
            UUID roleId,
            String accessScope) {
        tenantDb.setLocalTenant(tenantId);
        if (!authorization.userHasPermission(actingUserId, tenantId, "identity.staff.invite")) {
            throw new StaffInvitationForbiddenException();
        }
        assertInvitableRole(tenantId, actingUserId, organizationUnitId, roleId, accessScope);
        String phone = PhoneE164.normalize(rawPhone);
        invitations.findByTenantIdAndPhoneE164AndStatus(tenantId, phone, STATUS_PENDING).ifPresent(existing -> {
            throw new StaffInvitationConflictException();
        });
        TokenBundle token = newToken();
        StaffInvitationEntity entity = new StaffInvitationEntity();
        entity.setTenantId(tenantId);
        entity.setInviteeName(inviteeName);
        entity.setPhoneE164(phone);
        entity.setOrganizationUnitId(organizationUnitId);
        entity.setRoleId(roleId);
        entity.setAccessScope(accessScope);
        entity.setInvitedBy(actingUserId);
        entity.setStatus(STATUS_PENDING);
        entity.setTokenHash(token.hash());
        entity.setExpiresAt(Instant.now().plus(inviteTtl));
        StaffInvitationEntity saved = invitations.save(entity);
        sendInviteSms(phone, tenantId, token.raw());
        audit.recordTenantAction(
                tenantId,
                actingUserId,
                "identity.staff.invite",
                "STAFF_INVITATION",
                saved.getId(),
                Map.of(),
                Map.of("inviteeName", inviteeName, "phoneE164", phone, "roleId", roleId.toString()));
        return new CreatedInvitation(saved.getId(), inviteUrl(tenantId, token.raw()), saved.getExpiresAt());
    }

    @Transactional
    public CreatedInvitation resend(UUID tenantId, UUID actingUserId, UUID invitationId) {
        tenantDb.setLocalTenant(tenantId);
        if (!authorization.userHasPermission(actingUserId, tenantId, "identity.staff.invite")) {
            throw new StaffInvitationForbiddenException();
        }
        StaffInvitationEntity entity = loadPending(tenantId, invitationId);
        TokenBundle token = newToken();
        entity.setTokenHash(token.hash());
        entity.setExpiresAt(Instant.now().plus(inviteTtl));
        invitations.save(entity);
        sendInviteSms(entity.getPhoneE164(), tenantId, token.raw());
        audit.recordTenantAction(
                tenantId,
                actingUserId,
                "identity.staff.invite.resend",
                "STAFF_INVITATION",
                entity.getId(),
                Map.of(),
                Map.of());
        return new CreatedInvitation(entity.getId(), inviteUrl(tenantId, token.raw()), entity.getExpiresAt());
    }

    @Transactional
    public void revoke(UUID tenantId, UUID actingUserId, UUID invitationId) {
        tenantDb.setLocalTenant(tenantId);
        if (!authorization.userHasPermission(actingUserId, tenantId, "identity.staff.manage")) {
            throw new StaffInvitationForbiddenException();
        }
        StaffInvitationEntity entity = loadPending(tenantId, invitationId);
        entity.setStatus(STATUS_REVOKED);
        invitations.save(entity);
        audit.recordTenantAction(
                tenantId,
                actingUserId,
                "identity.staff.invite.revoke",
                "STAFF_INVITATION",
                entity.getId(),
                Map.of(),
                Map.of());
    }

    @Transactional
    public InvitePreview preview(UUID tenantId, String rawToken) {
        StaffInvitationEntity invite = resolveInvite(tenantId, rawToken);
        return new InvitePreview(invite.getInviteeName(), invite.getExpiresAt());
    }

    @Transactional
    public OtpChallengeService.IssuedChallenge startAcceptance(
            UUID tenantId, String rawToken, String rawPhone, String clientKey) {
        StaffInvitationEntity invite = resolveInvite(tenantId, rawToken);
        String phone = PhoneE164.normalize(rawPhone);
        if (!phone.equals(invite.getPhoneE164())) {
            throw new OnboardingRejectedException();
        }
        tenantDb.setLocalTenant(tenantId);
        return otp.issue(
                phone,
                VerificationPurpose.STAFF_INVITE,
                tenantId,
                Map.of("invitationId", invite.getId().toString()),
                clientKey);
    }

    @Transactional
    public String verifyAcceptancePhone(UUID tenantId, UUID challengeId, String rawPhone, String code) {
        tenantDb.setLocalTenant(tenantId);
        return otp.verifyAndContinue(challengeId, rawPhone, code, VerificationPurpose.STAFF_INVITE);
    }

    @Transactional
    public void completeAcceptance(UUID tenantId, String continuation, String password, String email) {
        tenantDb.setLocalTenant(tenantId);
        VerificationChallengeEntity challenge = loadOpenContinuation(continuation, VerificationPurpose.STAFF_INVITE);
        if (challenge.getTenantId() == null || !tenantId.equals(challenge.getTenantId())) {
            throw new OnboardingRejectedException();
        }
        UUID invitationId = UUID.fromString(readBinding(challenge).path("invitationId").asText());
        StaffInvitationEntity invite =
                invitations.findByTenantIdAndId(tenantId, invitationId).orElseThrow(OnboardingRejectedException::new);
        if (!STATUS_PENDING.equals(invite.getStatus()) || invite.getExpiresAt().isBefore(Instant.now())) {
            throw new OnboardingRejectedException();
        }
        String phone = invite.getPhoneE164();
        char[] secret = password.toCharArray();
        UUID userId;
        try {
            if (email != null && !email.isBlank()) {
                UUID emailOwner = identity.findUserIdByEmail(email).orElse(null);
                UUID phoneOwner = identity.findUserIdByPhoneE164(phone).orElse(null);
                if (emailOwner != null && (phoneOwner == null || !emailOwner.equals(phoneOwner))) {
                    throw new OnboardingRejectedException();
                }
            }
            var kc = keycloak.ensureUser(phone, email, invite.getInviteeName(), secret);
            userId = identity
                    .provisionPhoneUser(kc.keycloakUserId(), phone, email, invite.getInviteeName(), true)
                    .userId();
        } catch (DuplicateEmailException ex) {
            throw new OnboardingRejectedException();
        } finally {
            java.util.Arrays.fill(secret, '\0');
        }
        memberships.ensureActiveMembership(tenantId, userId);
        UUID organizationUnitId =
                "TENANT".equals(invite.getAccessScope()) || "SELF".equals(invite.getAccessScope())
                        ? null
                        : invite.getOrganizationUnitId();
        roleAssignments.assignRole(
                tenantId, userId, invite.getRoleId(), invite.getAccessScope(), organizationUnitId, invite.getInvitedBy());
        invite.setStatus(STATUS_ACCEPTED);
        invite.setAcceptedAt(Instant.now());
        invite.setAcceptedUserId(userId);
        invitations.save(invite);
        challenge.setConsumedAt(Instant.now());
        challenges.save(challenge);
        audit.recordTenantAction(
                tenantId,
                userId,
                "identity.staff.invite.accept",
                "USER",
                userId,
                Map.of(),
                Map.of("invitationId", invite.getId().toString()));
    }

    private void assertInvitableRole(
            UUID tenantId, UUID actingUserId, UUID organizationUnitId, UUID roleId, String accessScope) {
        if (!organizationHierarchy.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new StaffInvitationValidationException("Organization unit not found in tenant");
        }
        unitAccess.assertCanManage(actingUserId, tenantId, organizationUnitId);
        if ("TENANT".equals(accessScope)) {
            unitAccess.assertTenantWideOrganizationManage(actingUserId, tenantId);
        } else if ("ORGANIZATION_UNIT".equals(accessScope) || "SUBTREE".equals(accessScope)) {
            unitAccess.assertCanManage(actingUserId, tenantId, organizationUnitId);
        } else {
            throw new StaffInvitationValidationException("Unsupported access scope for staff invite");
        }
        roleAssignments.assertCanAssignRole(tenantId, actingUserId, roleId);
    }

    private StaffInvitationEntity resolveInvite(UUID tenantId, String rawToken) {
        tenantDb.setLocalTenant(tenantId);
        StaffInvitationEntity invite = invitations
                .findByTenantIdAndTokenHashAndStatus(tenantId, hashToken(rawToken), STATUS_PENDING)
                .orElseThrow(OnboardingRejectedException::new);
        if (invite.getExpiresAt().isBefore(Instant.now())) {
            invite.setStatus(STATUS_EXPIRED);
            invitations.save(invite);
            throw new OnboardingRejectedException();
        }
        return invite;
    }

    private StaffInvitationEntity loadPending(UUID tenantId, UUID invitationId) {
        StaffInvitationEntity entity =
                invitations.findByTenantIdAndId(tenantId, invitationId).orElseThrow(StaffInvitationNotFoundException::new);
        if (!STATUS_PENDING.equals(entity.getStatus())) {
            throw new StaffInvitationNotFoundException();
        }
        if (entity.getExpiresAt().isBefore(Instant.now())) {
            entity.setStatus(STATUS_EXPIRED);
            invitations.save(entity);
            throw new StaffInvitationNotFoundException();
        }
        return entity;
    }

    private void sendInviteSms(String phone, UUID tenantId, String rawToken) {
        String language = recipientLanguageApi.forSms(phone, tenantId, false);
        smsSender.send(
                phone,
                messageCatalogApi.format(
                        tenantId, language, "sms.staffInvite", Map.of("url", inviteUrl(tenantId, rawToken))));
    }

    private String inviteUrl(UUID tenantId, String rawToken) {
        return inviteLinkBaseUrl + "?tenantId=" + tenantId + "&token=" + rawToken;
    }

    private InvitationSummary toSummary(StaffInvitationEntity entity) {
        return new InvitationSummary(
                entity.getId(),
                entity.getInviteeName(),
                entity.getPhoneE164(),
                entity.getOrganizationUnitId(),
                entity.getRoleId(),
                entity.getAccessScope(),
                entity.getStatus(),
                entity.getExpiresAt(),
                entity.getAcceptedAt());
    }

    private VerificationChallengeEntity loadOpenContinuation(String continuation, VerificationPurpose purpose) {
        VerificationChallengeEntity challenge = challenges
                .findByContinuationSecretAndConsumedAtIsNull(continuation)
                .orElseThrow(OnboardingRejectedException::new);
        if (!purpose.name().equals(challenge.getPurpose())
                || challenge.getVerifiedAt() == null
                || challenge.getExpiresAt().isBefore(Instant.now())) {
            throw new OnboardingRejectedException();
        }
        return challenge;
    }

    private JsonNode readBinding(VerificationChallengeEntity challenge) {
        try {
            if (challenge.getBindingJson() == null || challenge.getBindingJson().isBlank()) {
                return objectMapper.createObjectNode();
            }
            return objectMapper.readTree(challenge.getBindingJson());
        } catch (Exception ex) {
            throw new OnboardingRejectedException();
        }
    }

    private static TokenBundle newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = HexFormat.of().formatHex(bytes);
        return new TokenBundle(raw, hashToken(raw));
    }

    private static String hashToken(String raw) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private record TokenBundle(String raw, String hash) {}

    public record InvitationSummary(
            UUID id,
            String inviteeName,
            String phoneE164,
            UUID organizationUnitId,
            UUID roleId,
            String accessScope,
            String status,
            Instant expiresAt,
            Instant acceptedAt) {}

    public record CreatedInvitation(UUID id, String inviteUrl, Instant expiresAt) {}

    public record InvitePreview(String inviteeName, Instant expiresAt) {}

    public static class StaffInvitationForbiddenException extends RuntimeException {}

    public static class StaffInvitationNotFoundException extends RuntimeException {}

    public static class StaffInvitationConflictException extends RuntimeException {}

    public static class StaffInvitationValidationException extends RuntimeException {
        public StaffInvitationValidationException(String message) {
            super(message);
        }
    }
}
package com.aquasense.identity.application;

import com.aquasense.identity.api.TenantMembershipApi;
import com.aquasense.identity.api.TenantMembershipCommandApi;
import com.aquasense.identity.infrastructure.TenantMembershipEntity;
import com.aquasense.identity.infrastructure.TenantMembershipRepository;
import com.aquasense.identity.infrastructure.UserEntity;
import com.aquasense.identity.infrastructure.UserRepository;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.platform.api.TenantWorkloadQuotaApi;
import com.aquasense.shared.events.TenantMembershipGrantedEvent;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class TenantMembershipService implements TenantMembershipApi, TenantMembershipCommandApi {

    @Override
    @Transactional
    public void grantWithInitialRole(UUID tenantId, UUID userId, String initialRoleCode) {
        grantMembership(tenantId, userId, initialRoleCode);
    }

    @Override
    @Transactional
    public void ensureActiveMembership(UUID tenantId, UUID userId) {
        tenantDatabaseSynchronization.setLocalTenant(tenantId);
        Optional<TenantMembershipEntity> existing = membershipRepository.findByTenantIdAndUserId(tenantId, userId);
        if (existing.isPresent()) {
            TenantMembershipEntity membership = existing.get();
            if (STATUS_ACTIVE.equals(membership.getStatus())) {
                return;
            }
            membership.setStatus(STATUS_ACTIVE);
            membershipRepository.save(membership);
            return;
        }
        grantMembership(tenantId, userId, null);
    }

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_REVOKED = "REVOKED";

    private final TenantMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final TenantQueryApi tenantQueryApi;
    private final ApplicationEventPublisher eventPublisher;
    private final TenantDatabaseSynchronization tenantDatabaseSynchronization;
    private final TenantWorkloadQuotaApi workloadQuotaApi;

    public TenantMembershipService(
            TenantMembershipRepository membershipRepository,
            UserRepository userRepository,
            TenantQueryApi tenantQueryApi,
            ApplicationEventPublisher eventPublisher,
            TenantDatabaseSynchronization tenantDatabaseSynchronization,
            TenantWorkloadQuotaApi workloadQuotaApi) {
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.tenantQueryApi = tenantQueryApi;
        this.eventPublisher = eventPublisher;
        this.tenantDatabaseSynchronization = tenantDatabaseSynchronization;
        this.workloadQuotaApi = workloadQuotaApi;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasActiveMembership(UUID userId, UUID tenantId) {
        return membershipRepository.existsByTenantIdAndUserIdAndStatus(tenantId, userId, STATUS_ACTIVE);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> listActiveMemberUserIds(UUID tenantId) {
        tenantDatabaseSynchronization.setLocalTenant(tenantId);
        return membershipRepository.findByTenantIdAndStatus(tenantId, STATUS_ACTIVE).stream()
                .map(TenantMembershipEntity::getUserId)
                .distinct()
                .sorted()
                .toList();
    }

    @Transactional
    public TenantMembershipEntity grantMembership(UUID tenantId, UUID userId) {
        return grantMembership(tenantId, userId, null);
    }

    @Transactional
    public TenantMembershipEntity grantMembership(UUID tenantId, UUID userId, String initialRoleCode) {
        tenantDatabaseSynchronization.setLocalTenant(tenantId);
        tenantQueryApi.getStatus(tenantId);
        UserEntity user = userRepository
                .findById(userId)
                .orElseThrow(() -> new UserNotFoundByIdException(userId));
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new InactiveUserException(user.getIdentityProviderId());
        }
        if (membershipRepository.existsByTenantIdAndUserIdAndStatus(tenantId, userId, STATUS_ACTIVE)) {
            throw new MembershipAlreadyExistsException(tenantId, userId);
        }
        workloadQuotaApi.assertCanAdd(tenantId, TenantWorkloadQuotaApi.WorkloadResource.TENANT_MEMBERSHIPS);
        TenantMembershipEntity entity = new TenantMembershipEntity();
        entity.setTenantId(tenantId);
        entity.setUserId(userId);
        entity.setStatus(STATUS_ACTIVE);
        TenantMembershipEntity saved = membershipRepository.save(entity);
        eventPublisher.publishEvent(new TenantMembershipGrantedEvent(tenantId, userId, initialRoleCode));
        return saved;
    }

    @Transactional
    public TenantMembershipEntity revokeMembership(UUID tenantId, UUID userId) {
        tenantDatabaseSynchronization.setLocalTenant(tenantId);
        tenantQueryApi.getStatus(tenantId);
        TenantMembershipEntity membership = membershipRepository
                .findByTenantIdAndUserId(tenantId, userId)
                .orElseThrow(() -> new MembershipNotFoundException(tenantId, userId));
        membership.setStatus(STATUS_REVOKED);
        return membershipRepository.save(membership);
    }
}
package com.aquasense.identity.application;

import com.aquasense.identity.infrastructure.TenantMembershipEntity;
import com.aquasense.identity.infrastructure.TenantMembershipRepository;
import com.aquasense.platform.api.TenantQueryApi;
import com.aquasense.platform.api.TenantStatus;
import com.aquasense.platform.api.TenantSummary;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class UserTenantMembershipQueryService {

    private final TenantMembershipRepository membershipRepository;
    private final TenantQueryApi tenantQueryApi;
    private final TenantDatabaseSynchronization tenantDatabaseSynchronization;

    public UserTenantMembershipQueryService(
            TenantMembershipRepository membershipRepository,
            TenantQueryApi tenantQueryApi,
            TenantDatabaseSynchronization tenantDatabaseSynchronization) {
        this.membershipRepository = membershipRepository;
        this.tenantQueryApi = tenantQueryApi;
        this.tenantDatabaseSynchronization = tenantDatabaseSynchronization;
    }

    @Transactional(readOnly = true)
    public List<UserTenantMembershipView> listActiveMemberships(UUID userId) {
        tenantDatabaseSynchronization.setLocalUser(userId);
        List<TenantMembershipEntity> memberships =
                membershipRepository.findByUserIdAndStatus(userId, TenantMembershipService.STATUS_ACTIVE);
        if (memberships.isEmpty()) {
            return List.of();
        }
        List<UUID> tenantIds = memberships.stream().map(TenantMembershipEntity::getTenantId).distinct().toList();
        Map<UUID, TenantSummary> summaries = tenantQueryApi.findSummariesByIds(tenantIds).stream()
                .collect(Collectors.toMap(TenantSummary::id, Function.identity()));
        return memberships.stream()
                .filter(m -> summaries.containsKey(m.getTenantId()))
                .filter(m -> summaries.get(m.getTenantId()).status() == TenantStatus.ACTIVE)
                .map(m -> {
                    TenantSummary summary = summaries.get(m.getTenantId());
                    return new UserTenantMembershipView(
                            m.getTenantId(), summary.name(), summary.code(), m.getStatus());
                })
                .sorted(Comparator.comparing(UserTenantMembershipView::tenantName))
                .toList();
    }

    public record UserTenantMembershipView(UUID tenantId, String tenantName, String tenantCode, String membershipStatus) {
    }
}
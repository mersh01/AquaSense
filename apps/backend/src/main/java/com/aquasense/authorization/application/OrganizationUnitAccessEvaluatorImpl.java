package com.aquasense.authorization.application;

import com.aquasense.authorization.domain.RoleAccessScope;
import com.aquasense.authorization.infrastructure.PermissionRepository;
import com.aquasense.authorization.infrastructure.RolePermissionRepository;
import com.aquasense.authorization.infrastructure.UserRoleEntity;
import com.aquasense.authorization.infrastructure.UserRoleRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.authorization.OrganizationUnitAccessEvaluator;
import com.aquasense.shared.security.Roles;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class OrganizationUnitAccessEvaluatorImpl implements OrganizationUnitAccessEvaluator {

    private final UserRoleRepository userRoleRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final PermissionRepository permissionRepository;
    private final OrganizationHierarchyApi organizationHierarchyApi;
    private final boolean devTenantAuthorityGrantsFullScope;

    public OrganizationUnitAccessEvaluatorImpl(
            UserRoleRepository userRoleRepository,
            RolePermissionRepository rolePermissionRepository,
            PermissionRepository permissionRepository,
            OrganizationHierarchyApi organizationHierarchyApi,
            @Value("${aquasense.security.dev-users.enabled:false}") boolean devUsersEnabled) {
        this.userRoleRepository = userRoleRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.permissionRepository = permissionRepository;
        this.organizationHierarchyApi = organizationHierarchyApi;
        this.devTenantAuthorityGrantsFullScope = devUsersEnabled;
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCanRead(UUID userId, UUID tenantId, UUID organizationUnitId) {
        if (!canAccess(userId, tenantId, organizationUnitId, "organization.read")) {
            throw new AccessDeniedException("Organization unit access denied");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCanManage(UUID userId, UUID tenantId, UUID organizationUnitId) {
        if (!canAccess(userId, tenantId, organizationUnitId, "organization.manage")) {
            throw new AccessDeniedException("Organization unit manage access denied");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void assertTenantWideOrganizationManage(UUID userId, UUID tenantId) {
        if (hasDevTenantBypass(tenantId) || hasTenantWideAccess(userId, tenantId, "organization.manage")) {
            return;
        }
        throw new AccessDeniedException("Tenant-wide organization manage access required");
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> filterReadableUnits(UUID userId, UUID tenantId, List<UUID> organizationUnitIds) {
        if (hasDevTenantBypass(tenantId) || hasTenantWideAccess(userId, tenantId, "organization.read")) {
            return organizationUnitIds;
        }
        Set<UUID> allowed = new HashSet<>();
        for (UUID unitId : organizationUnitIds) {
            if (canAccess(userId, tenantId, unitId, "organization.read")) {
                allowed.add(unitId);
            }
        }
        return organizationUnitIds.stream().filter(allowed::contains).toList();
    }

    private boolean canAccess(UUID userId, UUID tenantId, UUID organizationUnitId, String permissionCode) {
        if (hasDevTenantBypass(tenantId)) {
            return true;
        }
        Instant now = Instant.now();
        List<UserRoleEntity> assignments = userRoleRepository.findActiveByTenantIdAndUserId(tenantId, userId, now);
        for (UserRoleEntity assignment : assignments) {
            if (!roleGrantsPermission(assignment.getRoleId(), permissionCode)) {
                continue;
            }
            if (matchesScope(tenantId, assignment, organizationUnitId)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasTenantWideAccess(UUID userId, UUID tenantId, String permissionCode) {
        Instant now = Instant.now();
        return userRoleRepository.findActiveByTenantIdAndUserId(tenantId, userId, now).stream()
                .anyMatch(assignment -> RoleAccessScope.TENANT.equals(assignment.getAccessScope())
                        && roleGrantsPermission(assignment.getRoleId(), permissionCode));
    }

    private boolean matchesScope(UUID tenantId, UserRoleEntity assignment, UUID organizationUnitId) {
        return switch (assignment.getAccessScope()) {
            case RoleAccessScope.TENANT -> true;
            case RoleAccessScope.ORGANIZATION_UNIT -> assignment.getOrganizationUnitId() != null
                    && assignment.getOrganizationUnitId().equals(organizationUnitId);
            case RoleAccessScope.SUBTREE -> assignment.getOrganizationUnitId() != null
                    && organizationHierarchyApi.isSameOrDescendant(
                            tenantId, assignment.getOrganizationUnitId(), organizationUnitId);
            case RoleAccessScope.SELF, RoleAccessScope.ASSIGNED_RESOURCE -> false;
            default -> false;
        };
    }

    private boolean roleGrantsPermission(UUID roleId, String permissionCode) {
        return rolePermissionRepository.findByIdRoleId(roleId).stream()
                .anyMatch(link -> permissionRepository
                        .findById(link.getId().getPermissionId())
                        .map(permission -> permissionCode.equals(permission.getCode()))
                        .orElse(false));
    }

    private boolean hasDevTenantBypass(UUID tenantId) {
        if (!devTenantAuthorityGrantsFullScope) {
            return false;
        }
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
}
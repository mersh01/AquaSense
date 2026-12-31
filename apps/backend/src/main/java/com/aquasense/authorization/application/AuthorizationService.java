package com.aquasense.authorization.application;

import com.aquasense.authorization.api.AuthorizationApi;
import com.aquasense.authorization.api.RoleAssignmentCommandApi;
import com.aquasense.authorization.infrastructure.PermissionEntity;
import com.aquasense.authorization.infrastructure.PermissionRepository;
import com.aquasense.authorization.infrastructure.RoleEntity;
import com.aquasense.authorization.infrastructure.RolePermissionEntity;
import com.aquasense.authorization.infrastructure.RolePermissionRepository;
import com.aquasense.authorization.infrastructure.RoleRepository;
import com.aquasense.authorization.infrastructure.UserRoleEntity;
import com.aquasense.authorization.domain.RoleAccessScope;
import com.aquasense.authorization.infrastructure.UserRoleRepository;
import com.aquasense.organization.api.OrganizationHierarchyApi;
import com.aquasense.shared.tenant.TenantDatabaseSynchronization;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthorizationService implements AuthorizationApi, RoleAssignmentCommandApi {

    public static final String ROLE_TENANT_MEMBER = "TENANT_MEMBER";
    public static final String ROLE_TENANT_ADMIN = "TENANT_ADMIN";
    public static final String ROLE_CUSTOMER_PORTAL = "CUSTOMER_PORTAL";
    public static final String ROLE_NATIONAL_REPORT_VIEWER = "NATIONAL_REPORT_VIEWER";

    private static final List<String> NATIONAL_REPORT_VIEWER_PERMISSIONS =
            List.of("report.national.read", "report.dashboard.read");

    private static final List<String> CUSTOMER_PORTAL_PERMISSIONS = List.of(
            "portal.account.self.read",
            "portal.account.self.contact",
            "portal.consumption.self.read",
            "portal.invoice.self.read",
            "portal.request.self.read",
            "portal.request.self.create",
            "support.ticket.self.read",
            "support.ticket.self.create");

    private static final List<String> TENANT_MEMBER_PERMISSIONS = List.of(
            "organization.read",
            "tenant.settings.read",
            "role.read",
            "customer.read",
            "connection.read",
            "device.read",
            "telemetry.read",
            "billing.period.read",
            "tariff.read",
            "billing.preview.read",
            "billing.invoice.read",
            "payment.read",
            "inventory.item.read",
            "inventory.location.read",
            "inventory.movement.read",
            "inventory.serial.read",
            "inventory.material.read",
            "inventory.material.request",
            "inventory.material.receive",
            "inventory.material.return",
            "inventory.material.use",
            "inventory.stockcount.read",
            "maintenance.request.read",
            "maintenance.workorder.read",
            "maintenance.schedule.read",
            "alert.read",
            "report.dashboard.read",
            "gis.asset.read",
            "gis.boundary.read");

    private static final List<String> TENANT_ADMIN_PERMISSIONS = List.of(
            "organization.read",
            "organization.manage",
            "tenant.settings.read",
            "tenant.settings.manage",
            "role.read",
            "role.manage",
            "tenant.membership.manage",
            "identity.staff.invite",
            "identity.staff.manage",
            "customer.read",
            "customer.create",
            "customer.update",
            "customer.registration.review",
            "connection.read",
            "connection.create",
            "connection.update",
            "device.read",
            "device.create",
            "device.update",
            "device.install",
            "device.credential.provision",
            "device.credential.revoke",
            "telemetry.read",
            "telemetry.ingest",
            "telemetry.replay",
            "telemetry.correct",
            "billing.period.read",
            "billing.period.manage",
            "tariff.read",
            "tariff.manage",
            "billing.preview.read",
            "billing.invoice.read",
            "billing.invoice.issue",
            "billing.invoice.cancel",
            "billing.invoice.adjust",
            "payment.read",
            "payment.record",
            "inventory.item.read",
            "inventory.item.manage",
            "inventory.location.read",
            "inventory.location.manage",
            "inventory.movement.read",
            "inventory.movement.manage",
            "inventory.serial.read",
            "inventory.serial.manage",
            "inventory.material.read",
            "inventory.material.request",
            "inventory.material.approve",
            "inventory.material.handover",
            "inventory.material.receive",
            "inventory.material.return",
            "inventory.material.use",
            "inventory.stockcount.read",
            "inventory.stockcount.manage",
            "inventory.stockcount.approve",
            "maintenance.request.read",
            "maintenance.request.create",
            "maintenance.request.manage",
            "maintenance.workorder.read",
            "maintenance.workorder.manage",
            "maintenance.schedule.read",
            "maintenance.schedule.manage",
            "file.read",
            "file.upload",
            "support.ticket.read",
            "support.ticket.create",
            "support.ticket.manage",
            "support.ticket.self.read",
            "support.ticket.self.create",
            "alert.read",
            "alert.create",
            "alert.manage",
            "report.dashboard.read",
            "audit.log.read",
            "gis.asset.read",
            "gis.asset.manage",
            "gis.boundary.read",
            "gis.boundary.manage",
            "translation.manage");

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final UserRoleRepository userRoleRepository;
    private final TenantDatabaseSynchronization tenantDatabaseSynchronization;
    private final OrganizationHierarchyApi organizationHierarchyApi;

    public AuthorizationService(
            RoleRepository roleRepository,
            PermissionRepository permissionRepository,
            RolePermissionRepository rolePermissionRepository,
            UserRoleRepository userRoleRepository,
            TenantDatabaseSynchronization tenantDatabaseSynchronization,
            OrganizationHierarchyApi organizationHierarchyApi) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.userRoleRepository = userRoleRepository;
        this.tenantDatabaseSynchronization = tenantDatabaseSynchronization;
        this.organizationHierarchyApi = organizationHierarchyApi;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean userHasPermission(UUID userId, UUID tenantId, String permissionCode) {
        return resolvePermissionCodes(userId, tenantId).contains(permissionCode);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean userHasPermissionForOrganizationUnit(
            UUID userId, UUID tenantId, String permissionCode, UUID organizationUnitId) {
        Instant now = Instant.now();
        List<UserRoleEntity> assignments = userRoleRepository.findActiveByTenantIdAndUserId(tenantId, userId, now);
        for (UserRoleEntity assignment : assignments) {
            if (!roleGrantsPermission(assignment.getRoleId(), permissionCode)) {
                continue;
            }
            if (matchesOrganizationScope(tenantId, assignment, organizationUnitId)) {
                return true;
            }
        }
        return false;
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> listUserIdsWithPermissionForOrganizationUnit(
            UUID tenantId, String permissionCode, UUID organizationUnitId) {
        Instant now = Instant.now();
        LinkedHashSet<UUID> userIds = new LinkedHashSet<>();
        for (UserRoleEntity assignment : userRoleRepository.findActiveByTenantId(tenantId, now)) {
            if (!roleGrantsPermission(assignment.getRoleId(), permissionCode)) {
                continue;
            }
            if (!matchesOrganizationScope(tenantId, assignment, organizationUnitId)) {
                continue;
            }
            userIds.add(assignment.getUserId());
        }
        return List.copyOf(userIds);
    }

  private boolean matchesOrganizationScope(UUID tenantId, UserRoleEntity assignment, UUID organizationUnitId) {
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

    @Override
    @Transactional(readOnly = true)
    public Set<String> resolvePermissionCodes(UUID userId, UUID tenantId) {
        return new LinkedHashSet<>(userRoleRepository.findPermissionCodesForUser(userId, tenantId));
    }

    @Override
    @Transactional
    public void bootstrapTenantRoles(UUID tenantId) {
        tenantDatabaseSynchronization.setLocalTenant(tenantId);
        if (!roleRepository.existsByTenantIdAndCode(tenantId, ROLE_TENANT_MEMBER)) {
            RoleEntity member =
                    createTenantRole(tenantId, "Tenant member", ROLE_TENANT_MEMBER, "Default read-only tenant access");
            attachPermissions(member.getId(), TENANT_MEMBER_PERMISSIONS);
            RoleEntity admin = createTenantRole(
                    tenantId, "Tenant administrator", ROLE_TENANT_ADMIN, "Full tenant administration");
            attachPermissions(admin.getId(), TENANT_ADMIN_PERMISSIONS);
        }
        if (!roleRepository.existsByTenantIdAndCode(tenantId, ROLE_CUSTOMER_PORTAL)) {
            RoleEntity portal = createTenantRole(
                    tenantId,
                    "Customer portal user",
                    ROLE_CUSTOMER_PORTAL,
                    "Self-service portal access for linked customer users");
            attachPermissions(portal.getId(), CUSTOMER_PORTAL_PERMISSIONS);
        }
        if (!roleRepository.existsByTenantIdAndCode(tenantId, ROLE_NATIONAL_REPORT_VIEWER)) {
            RoleEntity national = createTenantRole(
                    tenantId,
                    "National report viewer",
                    ROLE_NATIONAL_REPORT_VIEWER,
                    "View authorized national aggregate indicators across participating tenants");
            attachPermissions(national.getId(), NATIONAL_REPORT_VIEWER_PERMISSIONS);
        }
    }

    @Override
    @Transactional
    public void assignDefaultMemberRole(UUID tenantId, UUID userId) {
        tenantDatabaseSynchronization.setLocalTenant(tenantId);
        RoleEntity memberRole = roleRepository
                .findByTenantIdAndCode(tenantId, ROLE_TENANT_MEMBER)
                .orElseGet(() -> {
                    bootstrapTenantRoles(tenantId);
                    return roleRepository
                            .findByTenantIdAndCode(tenantId, ROLE_TENANT_MEMBER)
                            .orElseThrow();
                });
        if (userRoleRepository.existsByTenantIdAndUserIdAndRoleIdAndOrganizationUnitId(
                tenantId, userId, memberRole.getId(), null)) {
            return;
        }
        UserRoleEntity assignment = new UserRoleEntity();
        assignment.setTenantId(tenantId);
        assignment.setUserId(userId);
        assignment.setRoleId(memberRole.getId());
        assignment.setAccessScope(RoleAccessScope.TENANT);
        userRoleRepository.save(assignment);
    }

    @Transactional
    public void assignInitialRoleByCode(UUID tenantId, UUID userId, String roleCode) {
        tenantDatabaseSynchronization.setLocalTenant(tenantId);
        RoleEntity role = roleRepository
                .findByTenantIdAndCode(tenantId, roleCode)
                .orElseThrow(() -> new RoleNotFoundByCodeException(roleCode));
        if (userRoleRepository.existsByTenantIdAndUserIdAndRoleIdAndOrganizationUnitId(
                tenantId, userId, role.getId(), null)) {
            return;
        }
        UserRoleEntity assignment = new UserRoleEntity();
        assignment.setTenantId(tenantId);
        assignment.setUserId(userId);
        assignment.setRoleId(role.getId());
        assignment.setAccessScope(RoleAccessScope.TENANT);
        userRoleRepository.save(assignment);
    }

    @Transactional
    public RoleEntity createCustomRole(UUID tenantId, String name, String code, String description) {
        if (roleRepository.existsByTenantIdAndCode(tenantId, code)) {
            throw new DuplicateRoleCodeException(tenantId, code);
        }
        return createTenantRole(tenantId, name, code, description);
    }

    @Transactional(readOnly = true)
    public List<PermissionEntity> listPermissionCatalog() {
        return permissionRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<RoleEntity> listTenantRoles(UUID tenantId) {
        return roleRepository.findByTenantId(tenantId);
    }

    @Transactional(readOnly = true)
    public RoleEntity getTenantRole(UUID tenantId, UUID roleId) {
        RoleEntity role = roleRepository.findById(roleId).orElseThrow(() -> new RoleNotFoundException(roleId));
        if (role.getTenantId() == null || !role.getTenantId().equals(tenantId)) {
            throw new RoleNotFoundException(roleId);
        }
        return role;
    }

    @Transactional
    public void replaceRolePermissions(
            UUID tenantId, UUID roleId, List<String> permissionCodes, UUID actingUserId) {
        RoleEntity role = getTenantRole(tenantId, roleId);
        List<PermissionEntity> permissions = permissionRepository.findByCodeIn(permissionCodes);
        if (permissions.size() != new LinkedHashSet<>(permissionCodes).size()) {
            throw new UnknownPermissionCodeException();
        }
        assertActingUserCanDelegatePermissions(tenantId, actingUserId, permissionCodes);
        for (PermissionEntity permission : permissions) {
            if ("platform.tenant.manage".equals(permission.getCode()) && role.getTenantId() != null) {
                throw new PermissionNotAllowedForTenantRoleException(permission.getCode());
            }
        }
        rolePermissionRepository.deleteByRoleId(role.getId());
        for (PermissionEntity permission : permissions) {
            RolePermissionEntity link = new RolePermissionEntity();
            RolePermissionEntity.RolePermissionId id = new RolePermissionEntity.RolePermissionId();
            id.setRoleId(role.getId());
            id.setPermissionId(permission.getId());
            link.setId(id);
            rolePermissionRepository.save(link);
        }
    }

    @Transactional(readOnly = true)
    public List<String> listRolePermissionCodes(UUID tenantId, UUID roleId) {
        RoleEntity role = getTenantRole(tenantId, roleId);
        return rolePermissionRepository.findByIdRoleId(role.getId()).stream()
                .map(rp -> permissionRepository
                        .findById(rp.getId().getPermissionId())
                        .orElseThrow()
                        .getCode())
                .sorted()
                .toList();
    }

    @Override
    @Transactional
    public UUID assignRole(
            UUID tenantId,
            UUID userId,
            UUID roleId,
            String accessScope,
            UUID organizationUnitId,
            UUID assignedBy) {
        return assignRole(tenantId, userId, roleId, accessScope, organizationUnitId, null, null, null, null, assignedBy)
                .getId();
    }

    @Override
    @Transactional(readOnly = true)
    public void assertCanAssignRole(UUID tenantId, UUID actingUserId, UUID roleId) {
        assertActingUserCanDelegatePermissions(tenantId, actingUserId, listRolePermissionCodes(tenantId, roleId));
    }

    @Transactional
    public UserRoleEntity assignRole(
            UUID tenantId,
            UUID userId,
            UUID roleId,
            String accessScope,
            UUID organizationUnitId,
            Instant validFrom,
            Instant validUntil,
            String resourceType,
            UUID resourceId,
            UUID assignedBy) {
        validateAccessScope(tenantId, accessScope, organizationUnitId, resourceType, resourceId);
        RoleEntity role = getTenantRole(tenantId, roleId);
        if (userRoleRepository.existsByTenantIdAndUserIdAndRoleIdAndOrganizationUnitId(
                tenantId, userId, role.getId(), organizationUnitId)) {
            throw new RoleAssignmentAlreadyExistsException(tenantId, userId, roleId);
        }
        assertActingUserCanDelegatePermissions(tenantId, assignedBy, listRolePermissionCodes(tenantId, roleId));
        UserRoleEntity entity = new UserRoleEntity();
        entity.setTenantId(tenantId);
        entity.setUserId(userId);
        entity.setRoleId(role.getId());
        entity.setAccessScope(accessScope);
        entity.setOrganizationUnitId(organizationUnitId);
        entity.setValidFrom(validFrom != null ? validFrom : Instant.now());
        entity.setValidUntil(validUntil);
        entity.setResourceType(resourceType);
        entity.setResourceId(resourceId);
        entity.setAssignedBy(assignedBy);
        return userRoleRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public List<UserRoleEntity> listRoleAssignments(UUID tenantId, UUID userId) {
        return userId != null
                ? userRoleRepository.findByTenantIdAndUserIdOrderByCreatedAtDesc(tenantId, userId)
                : userRoleRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    @Transactional
    public void revokeRoleAssignment(UUID tenantId, UUID assignmentId) {
        UserRoleEntity assignment = userRoleRepository
                .findByTenantIdAndId(tenantId, assignmentId)
                .orElseThrow(() -> new RoleAssignmentNotFoundException(assignmentId));
        userRoleRepository.delete(assignment);
    }

    private void validateAccessScope(
            UUID tenantId,
            String accessScope,
            UUID organizationUnitId,
            String resourceType,
            UUID resourceId) {
        if (RoleAccessScope.TENANT.equals(accessScope) || RoleAccessScope.SELF.equals(accessScope)) {
            if (organizationUnitId != null || resourceId != null || resourceType != null) {
                throw new InvalidRoleAccessScopeException("Tenant/self assignments cannot specify org unit or resource");
            }
            return;
        }
        if (RoleAccessScope.ASSIGNED_RESOURCE.equals(accessScope)) {
            if (organizationUnitId != null) {
                throw new InvalidRoleAccessScopeException("Assigned-resource scope cannot specify an organization unit");
            }
            if (resourceType == null || resourceType.isBlank() || resourceId == null) {
                throw new InvalidRoleAccessScopeException("Assigned-resource scope requires resourceType and resourceId");
            }
            return;
        }
        if (organizationUnitId == null) {
            throw new InvalidRoleAccessScopeException("Organization unit is required for unit-scoped assignments");
        }
        if (resourceId != null || resourceType != null) {
            throw new InvalidRoleAccessScopeException("Organization unit scope cannot specify assigned resources");
        }
        if (!organizationHierarchyApi.unitExistsInTenant(tenantId, organizationUnitId)) {
            throw new InvalidRoleAccessScopeException("Organization unit not found in tenant");
        }
        if (!RoleAccessScope.ORGANIZATION_UNIT.equals(accessScope) && !RoleAccessScope.SUBTREE.equals(accessScope)) {
            throw new InvalidRoleAccessScopeException("Unsupported access scope");
        }
    }

    private RoleEntity createTenantRole(UUID tenantId, String name, String code, String description) {
        RoleEntity role = new RoleEntity();
        role.setTenantId(tenantId);
        role.setName(name);
        role.setCode(code);
        role.setDescription(description);
        role.setStatus(RoleEntity.STATUS_ACTIVE);
        return roleRepository.save(role);
    }

    private void assertActingUserCanDelegatePermissions(
            UUID tenantId, UUID actingUserId, Collection<String> permissionsToDelegate) {
        Set<String> actorPermissions = resolvePermissionCodes(actingUserId, tenantId);
        if (!actorPermissions.containsAll(permissionsToDelegate)) {
            throw new InsufficientDelegationScopeException();
        }
    }

    private void attachPermissions(UUID roleId, List<String> permissionCodes) {
        List<PermissionEntity> permissions = permissionRepository.findByCodeIn(permissionCodes);
        for (PermissionEntity permission : permissions) {
            RolePermissionEntity link = new RolePermissionEntity();
            RolePermissionEntity.RolePermissionId id = new RolePermissionEntity.RolePermissionId();
            id.setRoleId(roleId);
            id.setPermissionId(permission.getId());
            link.setId(id);
            rolePermissionRepository.save(link);
        }
    }
}
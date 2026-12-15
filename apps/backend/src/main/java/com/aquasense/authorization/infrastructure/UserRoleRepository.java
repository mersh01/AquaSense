package com.aquasense.authorization.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface UserRoleRepository extends JpaRepository<UserRoleEntity, UUID> {

    boolean existsByTenantIdAndUserIdAndRoleIdAndOrganizationUnitId(
            UUID tenantId, UUID userId, UUID roleId, UUID organizationUnitId);

    @Query(
            value =
                    """
                    SELECT DISTINCT p.code
                    FROM user_roles ur
                    INNER JOIN roles r ON r.id = ur.role_id AND r.status = 'ACTIVE'
                    INNER JOIN role_permissions rp ON rp.role_id = r.id
                    INNER JOIN permissions p ON p.id = rp.permission_id
                    WHERE ur.user_id = :userId AND ur.tenant_id = :tenantId
                    """,
            nativeQuery = true)
    List<String> findPermissionCodesForUser(@Param("userId") UUID userId, @Param("tenantId") UUID tenantId);
}
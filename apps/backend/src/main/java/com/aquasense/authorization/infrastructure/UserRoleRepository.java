package com.aquasense.authorization.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRoleRepository extends JpaRepository<UserRoleEntity, UUID> {

    Optional<UserRoleEntity> findByTenantIdAndId(UUID tenantId, UUID id);

    List<UserRoleEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    List<UserRoleEntity> findByTenantIdAndUserIdOrderByCreatedAtDesc(UUID tenantId, UUID userId);

    boolean existsByTenantIdAndUserIdAndRoleIdAndOrganizationUnitId(
            UUID tenantId, UUID userId, UUID roleId, UUID organizationUnitId);

    @Query(
            """
            SELECT ur FROM UserRoleEntity ur
            WHERE ur.tenantId = :tenantId AND ur.userId = :userId
              AND ur.validFrom <= :now
              AND (ur.validUntil IS NULL OR ur.validUntil > :now)
            """)
    List<UserRoleEntity> findActiveByTenantIdAndUserId(
            @Param("tenantId") UUID tenantId, @Param("userId") UUID userId, @Param("now") Instant now);

    @Query(
            """
            SELECT ur FROM UserRoleEntity ur
            WHERE ur.tenantId = :tenantId
              AND ur.validFrom <= :now
              AND (ur.validUntil IS NULL OR ur.validUntil > :now)
            """)
    List<UserRoleEntity> findActiveByTenantId(@Param("tenantId") UUID tenantId, @Param("now") Instant now);

    @Query(
            value =
                    """
                    SELECT DISTINCT p.code
                    FROM user_roles ur
                    INNER JOIN roles r ON r.id = ur.role_id AND r.status = 'ACTIVE'
                    INNER JOIN role_permissions rp ON rp.role_id = r.id
                    INNER JOIN permissions p ON p.id = rp.permission_id
                    WHERE ur.user_id = :userId AND ur.tenant_id = :tenantId
                      AND ur.valid_from <= now()
                      AND (ur.valid_until IS NULL OR ur.valid_until > now())
                    """,
            nativeQuery = true)
    List<String> findPermissionCodesForUser(@Param("userId") UUID userId, @Param("tenantId") UUID tenantId);
}
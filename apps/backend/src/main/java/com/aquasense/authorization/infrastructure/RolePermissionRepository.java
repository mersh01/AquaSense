package com.aquasense.authorization.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface RolePermissionRepository
        extends JpaRepository<RolePermissionEntity, RolePermissionEntity.RolePermissionId> {

    List<RolePermissionEntity> findByIdRoleId(UUID roleId);

    @Modifying
    @Query("delete from RolePermissionEntity rp where rp.id.roleId = :roleId")
    void deleteByRoleId(@Param("roleId") UUID roleId);
}
package com.aquasense.authorization.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(name = "role_permissions")
public class RolePermissionEntity {

    @EmbeddedId
    private RolePermissionId id;

    public RolePermissionId getId() {
        return id;
    }

    public void setId(RolePermissionId id) {
        this.id = id;
    }

    @Embeddable
    public static class RolePermissionId implements Serializable {

        @Column(name = "role_id", nullable = false)
        private UUID roleId;

        @Column(name = "permission_id", nullable = false)
        private UUID permissionId;

        public UUID getRoleId() {
            return roleId;
        }

        public void setRoleId(UUID roleId) {
            this.roleId = roleId;
        }

        public UUID getPermissionId() {
            return permissionId;
        }

        public void setPermissionId(UUID permissionId) {
            this.permissionId = permissionId;
        }
    }
}
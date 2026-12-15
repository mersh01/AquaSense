package com.aquasense.organization.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "organization_level_rules")
public class OrganizationLevelRuleEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "parent_level_id", nullable = false)
    private UUID parentLevelId;

    @Column(name = "child_level_id", nullable = false)
    private UUID childLevelId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public void setTenantId(UUID tenantId) {
        this.tenantId = tenantId;
    }

    public UUID getParentLevelId() {
        return parentLevelId;
    }

    public void setParentLevelId(UUID parentLevelId) {
        this.parentLevelId = parentLevelId;
    }

    public UUID getChildLevelId() {
        return childLevelId;
    }

    public void setChildLevelId(UUID childLevelId) {
        this.childLevelId = childLevelId;
    }
}
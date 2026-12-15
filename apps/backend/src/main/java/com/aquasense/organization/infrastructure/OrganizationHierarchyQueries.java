package com.aquasense.organization.infrastructure;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class OrganizationHierarchyQueries {

    private final JdbcTemplate jdbcTemplate;

    public OrganizationHierarchyQueries(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UUID> findChildren(UUID tenantId, UUID unitId) {
        return jdbcTemplate.queryForList(
                """
                        SELECT id FROM organization_units
                        WHERE tenant_id = ? AND parent_id = ?
                        ORDER BY name
                        """,
                UUID.class,
                tenantId,
                unitId);
    }

    public List<UUID> findAncestors(UUID tenantId, UUID unitId) {
        return jdbcTemplate.queryForList(
                """
                        WITH RECURSIVE ancestors AS (
                            SELECT id, parent_id FROM organization_units
                            WHERE tenant_id = ? AND id = ?
                            UNION ALL
                            SELECT parent.id, parent.parent_id
                            FROM organization_units parent
                            INNER JOIN ancestors child ON child.parent_id = parent.id
                            WHERE parent.tenant_id = ?
                        )
                        SELECT id FROM ancestors WHERE id <> ?
                        """,
                UUID.class,
                tenantId,
                unitId,
                tenantId,
                unitId);
    }

    public List<UUID> findDescendants(UUID tenantId, UUID unitId) {
        return jdbcTemplate.queryForList(
                """
                        WITH RECURSIVE descendants AS (
                            SELECT id, parent_id FROM organization_units
                            WHERE tenant_id = ? AND id = ?
                            UNION ALL
                            SELECT child.id, child.parent_id
                            FROM organization_units child
                            INNER JOIN descendants parent ON child.parent_id = parent.id
                            WHERE child.tenant_id = ?
                        )
                        SELECT id FROM descendants WHERE id <> ?
                        """,
                UUID.class,
                tenantId,
                unitId,
                tenantId,
                unitId);
    }

    public boolean wouldCreateCycle(UUID tenantId, UUID unitId, UUID newParentId) {
        if (unitId.equals(newParentId)) {
            return true;
        }
        List<UUID> descendants = findDescendants(tenantId, unitId);
        return descendants.contains(newParentId);
    }
}
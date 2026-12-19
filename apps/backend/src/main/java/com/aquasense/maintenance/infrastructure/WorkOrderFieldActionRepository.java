package com.aquasense.maintenance.infrastructure;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class WorkOrderFieldActionRepository {

    private final JdbcTemplate jdbc;

    public WorkOrderFieldActionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Receipt> find(WorkOrderEntity order, UUID operationId) {
        return jdbc.query("""
                SELECT work_order_id, request_hash, result::text FROM work_order_field_actions
                WHERE tenant_id = ? AND user_id = ? AND operation_id = ?
                """, (rs, row) -> new Receipt(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)),
                order.getTenantId(), order.getAssignedTo(), operationId).stream().findFirst();
    }

    public boolean save(WorkOrderEntity order, UUID operationId, String action, String hash, String result) {
        return jdbc.update("""
                INSERT INTO work_order_field_actions
                    (tenant_id, user_id, operation_id, work_order_id, action, request_hash, result)
                VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb))
                ON CONFLICT (tenant_id, user_id, operation_id) DO NOTHING
                """, order.getTenantId(), order.getAssignedTo(), operationId, order.getId(), action, hash, result) == 1;
    }

    public record Receipt(UUID workOrderId, String requestHash, String result) {}
}

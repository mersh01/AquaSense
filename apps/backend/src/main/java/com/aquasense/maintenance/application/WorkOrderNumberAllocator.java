package com.aquasense.maintenance.application;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class WorkOrderNumberAllocator {

    private final JdbcTemplate jdbcTemplate;

    public WorkOrderNumberAllocator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public String allocate(UUID tenantId, Instant createdAt) {
        int year = createdAt.atZone(ZoneOffset.UTC).getYear();
        jdbcTemplate.update(
                """
                INSERT INTO work_order_number_sequences (tenant_id, sequence_year, next_value)
                VALUES (?, ?, 1)
                ON CONFLICT (tenant_id, sequence_year) DO NOTHING
                """,
                tenantId,
                year);
        Long assigned = jdbcTemplate.queryForObject(
                """
                SELECT next_value
                FROM work_order_number_sequences
                WHERE tenant_id = ? AND sequence_year = ?
                FOR UPDATE
                """,
                Long.class,
                tenantId,
                year);
        if (assigned == null) {
            throw new IllegalStateException("Work order number sequence is missing");
        }
        jdbcTemplate.update(
                """
                UPDATE work_order_number_sequences
                SET next_value = next_value + 1
                WHERE tenant_id = ? AND sequence_year = ?
                """,
                tenantId,
                year);
        return "WO-%d-%05d".formatted(year, assigned);
    }
}

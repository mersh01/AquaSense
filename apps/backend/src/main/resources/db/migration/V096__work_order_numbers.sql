-- Readable work order numbers, unique per tenant, allocated per calendar year.
-- Existing rows are numbered in creation order. Sequence rows continue after the
-- highest backfilled value so later creates stay unique under concurrency.

CREATE TABLE work_order_number_sequences (
    tenant_id      UUID NOT NULL REFERENCES tenants (id),
    sequence_year  INT NOT NULL,
    next_value     BIGINT NOT NULL DEFAULT 1,
    PRIMARY KEY (tenant_id, sequence_year),
    CONSTRAINT chk_work_order_number_sequences_year CHECK (sequence_year >= 2000),
    CONSTRAINT chk_work_order_number_sequences_positive CHECK (next_value >= 1)
);

ALTER TABLE work_orders
    ADD COLUMN work_order_number VARCHAR(20);

WITH numbered AS (
    SELECT
        id,
        tenant_id,
        'WO-'
            || EXTRACT(YEAR FROM created_at AT TIME ZONE 'UTC')::INT
            || '-'
            || LPAD(
                ROW_NUMBER() OVER (
                    PARTITION BY tenant_id, EXTRACT(YEAR FROM created_at AT TIME ZONE 'UTC')
                    ORDER BY created_at, id
                )::TEXT,
                5,
                '0'
            ) AS work_order_number
    FROM work_orders
)
UPDATE work_orders w
SET work_order_number = numbered.work_order_number
FROM numbered
WHERE w.tenant_id = numbered.tenant_id
  AND w.id = numbered.id;

INSERT INTO work_order_number_sequences (tenant_id, sequence_year, next_value)
SELECT
    tenant_id,
    EXTRACT(YEAR FROM created_at AT TIME ZONE 'UTC')::INT,
    MAX(
        CAST(SUBSTRING(work_order_number FROM 9) AS BIGINT)
    ) + 1
FROM work_orders
GROUP BY tenant_id, EXTRACT(YEAR FROM created_at AT TIME ZONE 'UTC');

ALTER TABLE work_orders
    ALTER COLUMN work_order_number SET NOT NULL;

ALTER TABLE work_orders
    ADD CONSTRAINT uq_work_orders_tenant_number UNIQUE (tenant_id, work_order_number);

ALTER TABLE work_order_number_sequences ENABLE ROW LEVEL SECURITY;
ALTER TABLE work_order_number_sequences FORCE ROW LEVEL SECURITY;
CREATE POLICY work_order_number_sequences_isolation ON work_order_number_sequences
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

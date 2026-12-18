-- FR-BIL-001: allow multiple tariff plan rows per business code with distinct effective dates.

ALTER TABLE tariff_plans DROP CONSTRAINT uq_tariff_plans_tenant_code;

CREATE UNIQUE INDEX uq_tariff_plans_tenant_code_effective
    ON tariff_plans (tenant_id, code, effective_from);
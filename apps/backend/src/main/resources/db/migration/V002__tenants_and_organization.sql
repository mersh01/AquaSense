-- Phase 2: tenants and configurable organization hierarchy

CREATE TABLE tenants (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(200) NOT NULL,
    code            VARCHAR(50) NOT NULL,
    status          VARCHAR(30) NOT NULL,
    contact_email   VARCHAR(255),
    contact_phone   VARCHAR(30),
    timezone        VARCHAR(100) NOT NULL,
    currency_code   VARCHAR(3) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_tenants_code UNIQUE (code),
    CONSTRAINT chk_tenants_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE'))
);

CREATE TABLE tenant_settings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    setting_key     VARCHAR(150) NOT NULL,
    setting_value   JSONB NOT NULL DEFAULT '{}',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_tenant_settings_key UNIQUE (tenant_id, setting_key)
);

CREATE TABLE organization_levels (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    name            VARCHAR(100) NOT NULL,
    code            VARCHAR(50) NOT NULL,
    depth           INTEGER NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_org_levels_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_org_levels_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT uq_org_levels_tenant_depth UNIQUE (tenant_id, depth),
    CONSTRAINT chk_org_levels_depth CHECK (depth >= 1)
);

CREATE TABLE organization_level_rules (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    parent_level_id     UUID NOT NULL,
    child_level_id      UUID NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_org_level_rules_parent
        FOREIGN KEY (tenant_id, parent_level_id)
        REFERENCES organization_levels (tenant_id, id),
    CONSTRAINT fk_org_level_rules_child
        FOREIGN KEY (tenant_id, child_level_id)
        REFERENCES organization_levels (tenant_id, id),
    CONSTRAINT uq_org_level_rules UNIQUE (tenant_id, parent_level_id, child_level_id),
    CONSTRAINT chk_org_level_rules_distinct CHECK (parent_level_id <> child_level_id)
);

CREATE TABLE organization_units (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    level_id        UUID NOT NULL,
    parent_id       UUID,
    name            VARCHAR(200) NOT NULL,
    code            VARCHAR(100) NOT NULL,
    description     TEXT,
    status          VARCHAR(30) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_org_units_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_org_units_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT fk_org_units_level
        FOREIGN KEY (tenant_id, level_id)
        REFERENCES organization_levels (tenant_id, id),
    CONSTRAINT fk_org_units_parent
        FOREIGN KEY (tenant_id, parent_id)
        REFERENCES organization_units (tenant_id, id),
    CONSTRAINT chk_org_units_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_tenant_settings_tenant ON tenant_settings (tenant_id);
CREATE INDEX idx_org_levels_tenant ON organization_levels (tenant_id);
CREATE INDEX idx_org_units_tenant ON organization_units (tenant_id);
CREATE INDEX idx_org_units_parent ON organization_units (tenant_id, parent_id);
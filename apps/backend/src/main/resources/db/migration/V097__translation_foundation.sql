-- Phase 1: per-tenant translation foundation.
-- Platform packs are shared and read-only to the runtime role.
-- Tenant languages and translations are isolated by tenant row-level security.

INSERT INTO permissions (code, module, action, description) VALUES
    ('translation.manage', 'translation', 'manage', 'Manage tenant languages and translations')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'translation.manage'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

CREATE TABLE platform_languages (
    code        VARCHAR(16) PRIMARY KEY,
    name        VARCHAR(80) NOT NULL,
    enabled     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_platform_languages_code CHECK (code ~ '^[a-z]{2}(-[a-z0-9]{2,8})?$')
);

CREATE TABLE platform_translations (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    language_code    VARCHAR(16) NOT NULL REFERENCES platform_languages (code),
    translation_key  VARCHAR(200) NOT NULL,
    value            TEXT NOT NULL,
    status           VARCHAR(20) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_platform_translations_language_key UNIQUE (language_code, translation_key),
    CONSTRAINT chk_platform_translations_status CHECK (status IN ('DRAFT', 'PUBLISHED')),
    CONSTRAINT chk_platform_translations_key CHECK (translation_key ~ '^[a-z][a-zA-Z0-9]*(\.[a-zA-Z0-9]+)+$')
);

CREATE TABLE platform_translation_versions (
    language_code  VARCHAR(16) PRIMARY KEY REFERENCES platform_languages (code),
    version        BIGINT NOT NULL DEFAULT 1,
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE tenant_languages (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id    UUID NOT NULL REFERENCES tenants (id),
    code         VARCHAR(16) NOT NULL,
    name         VARCHAR(80) NOT NULL,
    enabled      BOOLEAN NOT NULL DEFAULT TRUE,
    is_default   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_tenant_languages_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_tenant_languages_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT chk_tenant_languages_code CHECK (code ~ '^[a-z]{2}(-[a-z0-9]{2,8})?$')
);

CREATE UNIQUE INDEX uq_tenant_languages_one_default
    ON tenant_languages (tenant_id)
    WHERE is_default;

CREATE TABLE translations (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id        UUID NOT NULL REFERENCES tenants (id),
    language_code    VARCHAR(16) NOT NULL,
    translation_key  VARCHAR(200) NOT NULL,
    value            TEXT NOT NULL,
    status           VARCHAR(20) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_translations_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_translations_tenant_language_key UNIQUE (tenant_id, language_code, translation_key),
    CONSTRAINT fk_translations_tenant_language
        FOREIGN KEY (tenant_id, language_code) REFERENCES tenant_languages (tenant_id, code),
    CONSTRAINT chk_translations_status CHECK (status IN ('DRAFT', 'PUBLISHED')),
    CONSTRAINT chk_translations_key CHECK (translation_key ~ '^[a-z][a-zA-Z0-9]*(\.[a-zA-Z0-9]+)+$')
);

CREATE INDEX idx_translations_tenant_language_status
    ON translations (tenant_id, language_code, status);

CREATE TABLE tenant_translation_versions (
    tenant_id      UUID NOT NULL REFERENCES tenants (id),
    language_code  VARCHAR(16) NOT NULL,
    version        BIGINT NOT NULL DEFAULT 1,
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (tenant_id, language_code),
    CONSTRAINT fk_tenant_translation_versions_language
        FOREIGN KEY (tenant_id, language_code) REFERENCES tenant_languages (tenant_id, code)
);

ALTER TABLE tenant_languages ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_languages FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_languages_tenant_isolation ON tenant_languages
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE translations ENABLE ROW LEVEL SECURITY;
ALTER TABLE translations FORCE ROW LEVEL SECURITY;
CREATE POLICY translations_tenant_isolation ON translations
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE tenant_translation_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_translation_versions FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_translation_versions_tenant_isolation ON tenant_translation_versions
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE platform_languages ENABLE ROW LEVEL SECURITY;
ALTER TABLE platform_languages FORCE ROW LEVEL SECURITY;
CREATE POLICY platform_languages_read ON platform_languages
    FOR SELECT
    USING (true);

ALTER TABLE platform_translations ENABLE ROW LEVEL SECURITY;
ALTER TABLE platform_translations FORCE ROW LEVEL SECURITY;
CREATE POLICY platform_translations_read ON platform_translations
    FOR SELECT
    USING (true);

ALTER TABLE platform_translation_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE platform_translation_versions FORCE ROW LEVEL SECURITY;
CREATE POLICY platform_translation_versions_read ON platform_translation_versions
    FOR SELECT
    USING (true);

REVOKE INSERT, UPDATE, DELETE ON platform_languages FROM aquasense_app;
REVOKE INSERT, UPDATE, DELETE ON platform_translations FROM aquasense_app;
REVOKE INSERT, UPDATE, DELETE ON platform_translation_versions FROM aquasense_app;
GRANT SELECT ON platform_languages TO aquasense_app;
GRANT SELECT ON platform_translations TO aquasense_app;
GRANT SELECT ON platform_translation_versions TO aquasense_app;

INSERT INTO platform_languages (code, name, enabled) VALUES
    ('en', 'English', TRUE),
    ('am', 'Amharic', TRUE);

INSERT INTO platform_translation_versions (language_code, version) VALUES
    ('en', 1),
    ('am', 1);

INSERT INTO platform_translations (language_code, translation_key, value, status) VALUES
    ('en', 'public.app.name', 'AquaSense', 'PUBLISHED'),
    ('en', 'public.signIn.title', 'Sign in', 'PUBLISHED'),
    ('en', 'public.signIn.subtitle', 'Sign in to manage your water services, monitor your network, or view your account.', 'PUBLISHED'),
    ('en', 'public.signIn.submit', 'Sign in', 'PUBLISHED'),
    ('en', 'public.registration.title', 'Create an account', 'PUBLISHED'),
    ('en', 'public.registration.phone', 'Phone number', 'PUBLISHED'),
    ('en', 'public.registration.submit', 'Continue', 'PUBLISHED'),
    ('en', 'common.save', 'Save', 'PUBLISHED'),
    ('en', 'inventory.title', 'Inventory', 'PUBLISHED'),
    ('am', 'public.app.name', 'አኳሴንስ', 'PUBLISHED'),
    ('am', 'public.signIn.title', 'ግባ', 'PUBLISHED'),
    ('am', 'public.signIn.submit', 'ግባ', 'PUBLISHED'),
    ('am', 'inventory.title', 'ክምችት', 'PUBLISHED');

INSERT INTO tenant_languages (tenant_id, code, name, enabled, is_default)
SELECT t.id, 'en', 'English', TRUE, TRUE
FROM tenants t
WHERE NOT EXISTS (
    SELECT 1 FROM tenant_languages tl WHERE tl.tenant_id = t.id AND tl.code = 'en'
);

INSERT INTO tenant_translation_versions (tenant_id, language_code, version)
SELECT tl.tenant_id, tl.code, 1
FROM tenant_languages tl
WHERE NOT EXISTS (
    SELECT 1
    FROM tenant_translation_versions v
    WHERE v.tenant_id = tl.tenant_id AND v.language_code = tl.code
);

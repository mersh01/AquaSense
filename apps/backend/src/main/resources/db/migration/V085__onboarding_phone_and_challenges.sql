-- Onboarding: E.164 phones, OTP challenges, SMS rate limits (global tables, no tenant RLS)

ALTER TABLE users
    ADD COLUMN phone_e164 VARCHAR(20),
    ADD COLUMN phone_verified_at TIMESTAMPTZ,
    ADD COLUMN phone_verification_required BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX uq_users_phone_e164 ON users (phone_e164) WHERE phone_e164 IS NOT NULL;

CREATE TABLE verification_challenges (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_e164          VARCHAR(20) NOT NULL,
    purpose             VARCHAR(50) NOT NULL,
    code_hash           VARCHAR(255) NOT NULL,
    tenant_id           UUID REFERENCES tenants (id),
    binding_json        JSONB,
    max_attempts        INT NOT NULL DEFAULT 5,
    attempt_count       INT NOT NULL DEFAULT 0,
    expires_at          TIMESTAMPTZ NOT NULL,
    verified_at         TIMESTAMPTZ,
    consumed_at         TIMESTAMPTZ,
    continuation_secret VARCHAR(64),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_verification_challenges_purpose CHECK (purpose IN (
        'REGISTER', 'PASSWORD_RESET', 'PHONE_VERIFY', 'CUSTOMER_LINK', 'STAFF_INVITE', 'PHONE_CHANGE'
    ))
);

CREATE INDEX idx_verification_challenges_phone_purpose ON verification_challenges (phone_e164, purpose, created_at DESC);
CREATE INDEX idx_verification_challenges_continuation ON verification_challenges (continuation_secret)
    WHERE continuation_secret IS NOT NULL AND consumed_at IS NULL;

CREATE TABLE sms_send_counters (
    bucket_key   VARCHAR(200) PRIMARY KEY,
    window_start DATE NOT NULL,
    send_count   INT NOT NULL DEFAULT 0,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE staff_invitations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    invitee_name        VARCHAR(200) NOT NULL,
    phone_e164          VARCHAR(20) NOT NULL,
    organization_unit_id UUID NOT NULL,
    role_id             UUID NOT NULL REFERENCES roles (id),
    access_scope        VARCHAR(30) NOT NULL,
    invited_by          UUID NOT NULL REFERENCES users (id),
    status              VARCHAR(30) NOT NULL,
    token_hash          VARCHAR(255) NOT NULL,
    expires_at          TIMESTAMPTZ NOT NULL,
    accepted_at         TIMESTAMPTZ,
    accepted_user_id    UUID REFERENCES users (id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  CONSTRAINT chk_staff_invitations_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REVOKED', 'EXPIRED')),
  CONSTRAINT chk_staff_invitations_scope CHECK (access_scope IN ('TENANT', 'ORGANIZATION_UNIT', 'SUBTREE', 'SELF', 'ASSIGNED_RESOURCE'))
);

CREATE UNIQUE INDEX uq_staff_invitations_pending_phone ON staff_invitations (tenant_id, phone_e164)
    WHERE status = 'PENDING';
CREATE INDEX idx_staff_invitations_tenant ON staff_invitations (tenant_id, created_at DESC);

ALTER TABLE staff_invitations ENABLE ROW LEVEL SECURITY;
ALTER TABLE staff_invitations FORCE ROW LEVEL SECURITY;
CREATE POLICY staff_invitations_tenant_isolation ON staff_invitations
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE TABLE connection_registration_applications (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id     UUID NOT NULL REFERENCES tenants (id),
    user_id       UUID NOT NULL REFERENCES users (id),
    phone_e164    VARCHAR(20) NOT NULL,
    service_address VARCHAR(2000),
    notes         VARCHAR(2000),
    status        VARCHAR(30) NOT NULL,
    reviewed_by   UUID REFERENCES users (id),
    reviewed_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_connection_registration_applications_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE INDEX idx_connection_registration_applications_tenant ON connection_registration_applications (tenant_id, status);

ALTER TABLE connection_registration_applications ENABLE ROW LEVEL SECURITY;
ALTER TABLE connection_registration_applications FORCE ROW LEVEL SECURITY;
CREATE POLICY connection_registration_applications_tenant_isolation ON connection_registration_applications
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

UPDATE tenant_settings
SET setting_value = setting_value || '{"customerSelfRegistrationEnabled": true}'::jsonb
WHERE setting_key = 'general'
  AND NOT (setting_value ? 'customerSelfRegistrationEnabled');
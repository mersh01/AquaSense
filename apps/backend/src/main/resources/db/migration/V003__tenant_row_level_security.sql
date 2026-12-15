-- Defense-in-depth tenant isolation (ADR-0003)

DO $$
BEGIN
    CREATE ROLE aquasense_app LOGIN PASSWORD 'aquasense_test_password' NOSUPERUSER NOBYPASSRLS;
EXCEPTION
    WHEN duplicate_object THEN NULL;
END $$;

DO $$
BEGIN
    EXECUTE format('GRANT CONNECT ON DATABASE %I TO aquasense_app', current_database());
END $$;
GRANT USAGE ON SCHEMA public TO aquasense_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO aquasense_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO aquasense_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO aquasense_app;

ALTER TABLE tenant_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_settings FORCE ROW LEVEL SECURITY;
ALTER TABLE organization_levels ENABLE ROW LEVEL SECURITY;
ALTER TABLE organization_levels FORCE ROW LEVEL SECURITY;
ALTER TABLE organization_level_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE organization_level_rules FORCE ROW LEVEL SECURITY;
ALTER TABLE organization_units ENABLE ROW LEVEL SECURITY;
ALTER TABLE organization_units FORCE ROW LEVEL SECURITY;

CREATE POLICY tenant_settings_isolation ON tenant_settings
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE POLICY organization_levels_isolation ON organization_levels
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE POLICY organization_level_rules_isolation ON organization_level_rules
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE POLICY organization_units_isolation ON organization_units
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
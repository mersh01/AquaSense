-- FR-GIS-004 partial: location source, accuracy, and update history for geographic assets

CREATE TABLE geographic_asset_location_history (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id            UUID NOT NULL REFERENCES tenants (id),
    geographic_asset_id  UUID NOT NULL,
    changed_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    changed_by_user_id   UUID,
    change_kind          VARCHAR(30) NOT NULL,
    latitude             NUMERIC(10, 7),
    longitude            NUMERIC(10, 7),
    location_source      VARCHAR(50),
    accuracy_meters      NUMERIC(10, 2),
    geometry_geojson     JSONB,
    notes                VARCHAR(500),
    CONSTRAINT uq_geographic_asset_location_history_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_geographic_asset_location_history_asset
        FOREIGN KEY (tenant_id, geographic_asset_id)
        REFERENCES geographic_assets (tenant_id, id),
    CONSTRAINT chk_geographic_asset_location_history_kind CHECK (
        change_kind IN ('INITIAL', 'UPDATE', 'CORRECTION')
    )
);

CREATE INDEX idx_geographic_asset_location_history_asset
    ON geographic_asset_location_history (tenant_id, geographic_asset_id, changed_at DESC);

ALTER TABLE geographic_asset_location_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE geographic_asset_location_history FORCE ROW LEVEL SECURITY;

CREATE POLICY geographic_asset_location_history_tenant_isolation ON geographic_asset_location_history
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
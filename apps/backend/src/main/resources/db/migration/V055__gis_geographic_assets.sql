-- FR-GIS-001: geographic points, lines, and service-area polygons (portable lat/lon + GeoJSON when PostGIS unavailable in tests)

INSERT INTO permissions (code, module, action, description) VALUES
    ('gis.asset.read', 'gis', 'read', 'View geographic assets and map queries'),
    ('gis.asset.manage', 'gis', 'manage', 'Create and update geographic assets'),
    ('gis.boundary.read', 'gis', 'read', 'View service area boundaries'),
    ('gis.boundary.manage', 'gis', 'manage', 'Create and update service area boundaries');

CREATE TABLE geographic_assets (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id            UUID NOT NULL REFERENCES tenants (id),
    organization_unit_id UUID NOT NULL,
    asset_type           VARCHAR(100) NOT NULL,
    name                 VARCHAR(200) NOT NULL,
    geometry_type        VARCHAR(20) NOT NULL,
    latitude             NUMERIC(10, 7),
    longitude            NUMERIC(10, 7),
    geometry_geojson     JSONB,
    location_source      VARCHAR(50),
    accuracy_meters      NUMERIC(10, 2),
    metadata             JSONB,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_geographic_assets_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_geographic_assets_geometry_type CHECK (geometry_type IN ('POINT', 'LINESTRING', 'POLYGON'))
);

CREATE INDEX idx_geographic_assets_tenant_org ON geographic_assets (tenant_id, organization_unit_id);
CREATE INDEX idx_geographic_assets_tenant_point_bbox
    ON geographic_assets (tenant_id, latitude, longitude)
    WHERE geometry_type = 'POINT' AND latitude IS NOT NULL AND longitude IS NOT NULL;

ALTER TABLE geographic_assets ENABLE ROW LEVEL SECURITY;
ALTER TABLE geographic_assets FORCE ROW LEVEL SECURITY;

CREATE POLICY geographic_assets_tenant_isolation ON geographic_assets
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE TABLE service_boundaries (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id            UUID NOT NULL REFERENCES tenants (id),
    organization_unit_id UUID NOT NULL,
    name                 VARCHAR(200) NOT NULL,
    boundary_geojson     JSONB NOT NULL,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_service_boundaries_tenant_id UNIQUE (tenant_id, id)
);

CREATE INDEX idx_service_boundaries_tenant_org ON service_boundaries (tenant_id, organization_unit_id);

ALTER TABLE service_boundaries ENABLE ROW LEVEL SECURITY;
ALTER TABLE service_boundaries FORCE ROW LEVEL SECURITY;

CREATE POLICY service_boundaries_tenant_isolation ON service_boundaries
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
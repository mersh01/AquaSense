-- FR-GIS-002 partial: service connection coordinates and link to geographic map assets

ALTER TABLE service_connections
    ADD COLUMN service_latitude NUMERIC(10, 7),
    ADD COLUMN service_longitude NUMERIC(10, 7),
    ADD COLUMN service_location_source VARCHAR(50),
    ADD COLUMN service_location_accuracy_meters NUMERIC(10, 2);

ALTER TABLE geographic_assets
    ADD COLUMN linked_service_connection_id UUID;

CREATE UNIQUE INDEX uq_geographic_assets_linked_service_connection
    ON geographic_assets (tenant_id, linked_service_connection_id)
    WHERE linked_service_connection_id IS NOT NULL;

ALTER TABLE geographic_assets
    ADD CONSTRAINT fk_geographic_assets_linked_service_connection
        FOREIGN KEY (tenant_id, linked_service_connection_id)
        REFERENCES service_connections (tenant_id, id);
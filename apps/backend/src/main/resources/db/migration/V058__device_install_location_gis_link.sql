-- FR-GIS-002 partial: device install coordinates and link to geographic map assets

ALTER TABLE devices
    ADD COLUMN install_latitude NUMERIC(10, 7),
    ADD COLUMN install_longitude NUMERIC(10, 7),
    ADD COLUMN install_location_source VARCHAR(50),
    ADD COLUMN install_location_accuracy_meters NUMERIC(10, 2);

ALTER TABLE geographic_assets
    ADD COLUMN linked_device_id UUID;

CREATE UNIQUE INDEX uq_geographic_assets_linked_device
    ON geographic_assets (tenant_id, linked_device_id)
    WHERE linked_device_id IS NOT NULL;

ALTER TABLE geographic_assets
    ADD CONSTRAINT fk_geographic_assets_linked_device
        FOREIGN KEY (tenant_id, linked_device_id)
        REFERENCES devices (tenant_id, id);
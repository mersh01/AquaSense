-- FR-GIS-002 partial: work order site coordinates and GIS map linkage

ALTER TABLE work_orders
    ADD COLUMN site_latitude NUMERIC(10, 7),
    ADD COLUMN site_longitude NUMERIC(10, 7),
    ADD COLUMN site_location_source VARCHAR(50),
    ADD COLUMN site_location_accuracy_meters NUMERIC(10, 2);

ALTER TABLE geographic_assets
    ADD COLUMN linked_work_order_id UUID;

CREATE UNIQUE INDEX uq_geographic_assets_linked_work_order
    ON geographic_assets (tenant_id, linked_work_order_id)
    WHERE linked_work_order_id IS NOT NULL;

ALTER TABLE geographic_assets
    ADD CONSTRAINT fk_geographic_assets_linked_work_order
        FOREIGN KEY (tenant_id, linked_work_order_id)
        REFERENCES work_orders (tenant_id, id);
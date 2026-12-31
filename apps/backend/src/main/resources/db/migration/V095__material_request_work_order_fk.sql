-- Link material requests to work orders in the same tenant.
-- Existing rows with a null work_order_id are unchanged. Local scan before this
-- migration found no material_requests.work_order_id values, so no violators.

ALTER TABLE material_requests
    ADD CONSTRAINT fk_material_requests_work_order
        FOREIGN KEY (tenant_id, work_order_id)
        REFERENCES work_orders (tenant_id, id);

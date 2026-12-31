-- Phase 10 increment 3: consume holdings on work orders; link movements to work orders

INSERT INTO permissions (code, module, action, description) VALUES
    ('inventory.material.use', 'inventory', 'use', 'Issue material from personal custody onto work orders');

ALTER TABLE stock_movements
    ADD COLUMN work_order_id UUID;

ALTER TABLE material_request_lines
    ADD COLUMN used_quantity NUMERIC(20, 4) NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_material_request_lines_used CHECK (
        used_quantity <= received_quantity - returned_quantity
    );
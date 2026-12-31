-- Track quantity moved out of a request holder's custody, and who currently holds the remainder.

ALTER TABLE material_request_lines
    ADD COLUMN transferred_quantity NUMERIC(20, 4) NOT NULL DEFAULT 0,
    ADD COLUMN current_holder_user_id UUID REFERENCES users (id);

UPDATE material_request_lines l
SET current_holder_user_id = r.recipient_user_id
FROM material_requests r
WHERE r.tenant_id = l.tenant_id
  AND r.id = l.material_request_id
  AND l.received_quantity > 0;

ALTER TABLE material_request_lines
    ADD CONSTRAINT chk_material_request_lines_transferred_non_negative CHECK (transferred_quantity >= 0),
    ADD CONSTRAINT chk_material_request_lines_custody_balance CHECK (
        returned_quantity + used_quantity + transferred_quantity <= received_quantity
    );

ALTER TABLE material_request_lines DROP CONSTRAINT IF EXISTS chk_material_request_lines_used;
ALTER TABLE material_request_lines
    ADD CONSTRAINT chk_material_request_lines_used CHECK (
        used_quantity <= received_quantity - returned_quantity - transferred_quantity
    );

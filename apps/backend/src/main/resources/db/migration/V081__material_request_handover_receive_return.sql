-- Phase 10 increment 2: handover, receive, return quantities and statuses

INSERT INTO permissions (code, module, action, description) VALUES
    ('inventory.material.handover', 'inventory', 'handover', 'Hand over approved material to recipients'),
    ('inventory.material.receive', 'inventory', 'receive', 'Confirm receipt of handed material'),
    ('inventory.material.return', 'inventory', 'return', 'Return unused material from custody to store');

ALTER TABLE material_requests DROP CONSTRAINT chk_material_requests_status;
ALTER TABLE material_requests ADD CONSTRAINT chk_material_requests_status CHECK (status IN (
    'SUBMITTED', 'APPROVED', 'REJECTED', 'CANCELLED',
    'HANDED_OVER', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CLOSED'
));

ALTER TABLE material_request_lines
    ADD COLUMN handed_over_quantity NUMERIC(20, 4) NOT NULL DEFAULT 0,
    ADD COLUMN received_quantity NUMERIC(20, 4) NOT NULL DEFAULT 0,
    ADD COLUMN returned_quantity NUMERIC(20, 4) NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_material_request_lines_handover CHECK (
        (approved_quantity IS NULL AND handed_over_quantity = 0)
        OR (handed_over_quantity <= approved_quantity)
    ),
    ADD CONSTRAINT chk_material_request_lines_receive CHECK (received_quantity <= handed_over_quantity),
    ADD CONSTRAINT chk_material_request_lines_return CHECK (returned_quantity <= received_quantity);
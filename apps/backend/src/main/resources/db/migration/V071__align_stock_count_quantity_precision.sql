-- Match the balance and movement scale without recalculating historical counts.
ALTER TABLE stock_count_lines
    ALTER COLUMN system_quantity_on_hand TYPE NUMERIC(20, 4),
    ALTER COLUMN counted_quantity TYPE NUMERIC(20, 4),
    ALTER COLUMN variance_quantity TYPE NUMERIC(20, 4);

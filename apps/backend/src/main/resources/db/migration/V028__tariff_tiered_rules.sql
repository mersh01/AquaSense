-- Allow tiered (block) tariff calculation rules alongside linear

ALTER TABLE tariff_rules
    DROP CONSTRAINT IF EXISTS chk_tariff_rules_calculation;

ALTER TABLE tariff_rules
    ADD CONSTRAINT chk_tariff_rules_calculation
        CHECK (calculation_type IN ('LINEAR', 'TIERED'));
-- FR-TEN-005: configurable workload near-limit utilization threshold (default 80%)

UPDATE tenant_settings
SET setting_value = setting_value || '{"workloadQuotaNearLimitPercent": 80}'::jsonb
WHERE setting_key = 'general'
  AND NOT (setting_value ? 'workloadQuotaNearLimitPercent');
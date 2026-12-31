-- New tenants opt in to public self-registration. Existing rows keep the V085 value.
UPDATE tenant_settings
SET setting_value = setting_value || '{"customerSelfRegistrationEnabled": false}'::jsonb
WHERE setting_key = 'general'
  AND NOT (setting_value ? 'customerSelfRegistrationEnabled');

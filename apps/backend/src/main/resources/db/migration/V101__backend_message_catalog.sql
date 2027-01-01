-- Phase 4: SMS and system notification templates, plus stored alert message keys.
ALTER TABLE alerts
    ADD COLUMN title_key VARCHAR(200),
    ADD COLUMN description_key VARCHAR(200),
    ADD COLUMN message_params JSONB;

INSERT INTO platform_translations (language_code, translation_key, value, status) VALUES
    ('en', 'sms.otp', 'Your AquaSense code is {code}. It expires in {minutes} minutes.', 'PUBLISHED'),
    ('en', 'sms.staffInvite', 'You are invited to AquaSense. Open {url} to finish setup.', 'PUBLISHED'),
    ('en', 'alerts.highConsumptionTitle', 'High water consumption detected', 'PUBLISHED'),
    ('en', 'alerts.highConsumptionDescription', 'Interval consumption {consumption} {unit} ({periodStart} -> {periodEnd}) exceeded threshold {threshold} m3 (registers {startRegister} -> {endRegister})', 'PUBLISHED'),
    ('en', 'alerts.potentialLeakTitle', 'Potential continuous leak detected', 'PUBLISHED'),
    ('en', 'alerts.potentialLeakDescription', 'Sustained flow {flowPerHour} m3/h over {hours}h ({periodStart} -> {periodEnd}) exceeded threshold {threshold} m3/h', 'PUBLISHED'),
    ('am', 'sms.otp', 'የአኳሴንስ ኮድዎ {code} ነው። በ{minutes} ደቂቃ ውስጥ ያበቃል።', 'PUBLISHED'),
    ('am', 'sms.staffInvite', 'ወደ አኳሴንስ ተጋብዘዋል። ማዋቀሩን ለመጨረስ {url} ይክፈቱ።', 'PUBLISHED'),
    ('am', 'alerts.highConsumptionTitle', 'ከፍተኛ የውሃ ፍጆታ ተገኝቷል', 'PUBLISHED'),
    ('am', 'alerts.highConsumptionDescription', 'የክፍለ ጊዜ ፍጆታ {consumption} {unit} ({periodStart} -> {periodEnd}) ከገደቡ {threshold} m3 በላይ ነው (መለኪያ {startRegister} -> {endRegister})', 'PUBLISHED'),
    ('am', 'alerts.potentialLeakTitle', 'ቀጣይ ፍሳሽ ሊኖር ይችላል', 'PUBLISHED'),
    ('am', 'alerts.potentialLeakDescription', 'ቀጣይ ፍሰት {flowPerHour} m3/h ለ{hours} ሰዓት ({periodStart} -> {periodEnd}) ከገደቡ {threshold} m3/h በላይ ነው', 'PUBLISHED')
ON CONFLICT (language_code, translation_key) DO NOTHING;

UPDATE platform_translation_versions
SET version = version + 1, updated_at = NOW()
WHERE language_code IN ('en', 'am');

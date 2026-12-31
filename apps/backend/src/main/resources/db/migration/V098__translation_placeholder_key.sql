-- Phase 2: seed a placeholder-bearing English key so tenant edits can be validated.
INSERT INTO platform_translations (language_code, translation_key, value, status) VALUES
    ('en', 'public.signIn.welcome', 'Welcome, {name}', 'PUBLISHED')
ON CONFLICT (language_code, translation_key) DO NOTHING;

UPDATE platform_translation_versions
SET version = version + 1, updated_at = NOW()
WHERE language_code = 'en';

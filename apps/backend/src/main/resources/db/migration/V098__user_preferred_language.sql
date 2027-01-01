-- Phase 3: persist the signed-in user's language choice on the profile.
ALTER TABLE users
    ADD COLUMN preferred_language VARCHAR(16);

ALTER TABLE users
    ADD CONSTRAINT chk_users_preferred_language
    CHECK (preferred_language IS NULL OR preferred_language ~ '^[a-z]{2}(-[a-z0-9]{2,8})?$');

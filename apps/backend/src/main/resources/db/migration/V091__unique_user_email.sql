-- User email is unique among AquaSense accounts when present.
-- Comparison is case-insensitive. Blank emails are stored as NULL so they do not collide.

UPDATE users
SET email = NULLIF(lower(btrim(email)), '')
WHERE email IS NOT NULL;

WITH ranked AS (
    SELECT
        u.id,
        ROW_NUMBER() OVER (
            PARTITION BY lower(u.email)
            ORDER BY
                CASE WHEN EXISTS (
                    SELECT 1
                    FROM tenant_memberships tm
                    WHERE tm.user_id = u.id
                      AND tm.status = 'ACTIVE'
                ) THEN 0 ELSE 1 END,
                CASE WHEN u.phone_e164 IS NOT NULL THEN 0 ELSE 1 END,
                u.created_at ASC,
                u.id ASC
        ) AS rn
    FROM users u
    WHERE u.email IS NOT NULL
)
UPDATE users u
SET email = NULL,
    updated_at = NOW()
FROM ranked r
WHERE u.id = r.id
  AND r.rn > 1;

CREATE UNIQUE INDEX uq_users_email_lower
    ON users (lower(email))
    WHERE email IS NOT NULL;

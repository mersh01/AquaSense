-- Remove duplicate AquaSense user rows that share the same email (case-insensitive).
-- Keeps the canonical account using the same preference rules as V091, merges memberships/roles, then deletes losers.

WITH ranked AS (
    SELECT
        u.id,
        lower(u.email) AS email_key,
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
      AND btrim(u.email) <> ''
),
keepers AS (
    SELECT email_key, id AS keeper_id
    FROM ranked
    WHERE rn = 1
),
losers AS (
    SELECT r.id AS loser_id, k.keeper_id
    FROM ranked r
    INNER JOIN keepers k ON k.email_key = r.email_key
    WHERE r.rn > 1
),
merged_memberships AS (
    INSERT INTO tenant_memberships (tenant_id, user_id, status, created_at)
    SELECT tm.tenant_id, l.keeper_id, tm.status, tm.created_at
    FROM tenant_memberships tm
    INNER JOIN losers l ON tm.user_id = l.loser_id
    ON CONFLICT (tenant_id, user_id) DO NOTHING
    RETURNING 1
),
removed_memberships AS (
    DELETE FROM tenant_memberships tm
    USING losers l
    WHERE tm.user_id = l.loser_id
    RETURNING 1
),
merged_roles AS (
    INSERT INTO user_roles (
        id,
        tenant_id,
        user_id,
        role_id,
        organization_unit_id,
        assigned_by,
        created_at,
        access_scope,
        valid_from,
        valid_until,
        resource_type,
        resource_id
    )
    SELECT
        gen_random_uuid(),
        ur.tenant_id,
        l.keeper_id,
        ur.role_id,
        ur.organization_unit_id,
        CASE WHEN ur.assigned_by = l.loser_id THEN NULL ELSE ur.assigned_by END,
        ur.created_at,
        ur.access_scope,
        ur.valid_from,
        ur.valid_until,
        ur.resource_type,
        ur.resource_id
    FROM user_roles ur
    INNER JOIN losers l ON ur.user_id = l.loser_id
    ON CONFLICT (tenant_id, user_id, role_id, organization_unit_id) DO NOTHING
    RETURNING 1
),
removed_roles AS (
    DELETE FROM user_roles ur
    USING losers l
    WHERE ur.user_id = l.loser_id
    RETURNING 1
),
repoint_assignments AS (
    UPDATE user_roles ur
    SET assigned_by = NULL
    FROM losers l
    WHERE ur.assigned_by = l.loser_id
    RETURNING 1
),
repoint_staff_invites AS (
    UPDATE staff_invitations si
    SET invited_by = l.keeper_id
    FROM losers l
    WHERE si.invited_by = l.loser_id
    RETURNING 1
),
repoint_staff_accepted AS (
    UPDATE staff_invitations si
    SET accepted_user_id = l.keeper_id
    FROM losers l
    WHERE si.accepted_user_id = l.loser_id
    RETURNING 1
),
repoint_connection_apps AS (
    UPDATE connection_registration_applications cra
    SET user_id = l.keeper_id
    FROM losers l
    WHERE cra.user_id = l.loser_id
    RETURNING 1
),
clear_connection_reviewers AS (
    UPDATE connection_registration_applications cra
    SET reviewed_by = NULL
    FROM losers l
    WHERE cra.reviewed_by = l.loser_id
    RETURNING 1
),
removed_field_actions AS (
    DELETE FROM work_order_field_actions a
    USING losers l
    WHERE a.user_id = l.loser_id
    RETURNING 1
)
DELETE FROM users u
USING losers l
WHERE u.id = l.loser_id;
-- Allow authenticated user to read their own tenant_memberships rows when app.user_id is set
CREATE POLICY tenant_memberships_self_select ON tenant_memberships
    FOR SELECT
    USING (user_id = NULLIF(current_setting('app.user_id', true), '')::uuid);

INSERT INTO permissions (code, module, action, description) VALUES
    ('identity.staff.invite', 'identity', 'invite', 'Invite staff with SMS onboarding link'),
    ('identity.staff.manage', 'identity', 'manage', 'Resend, change role and deactivate staff invitations and memberships')
ON CONFLICT (code) DO NOTHING;
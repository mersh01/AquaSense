-- FR-POR-001: customer self-service portal permissions (account, consumption, invoices)

INSERT INTO permissions (code, module, action, description) VALUES
    ('portal.account.self.read', 'portal', 'read', 'View own customer profile, accounts, and service connections'),
    ('portal.consumption.self.read', 'portal', 'read', 'View own validated water consumption'),
    ('portal.invoice.self.read', 'portal', 'read', 'View own issued invoices');

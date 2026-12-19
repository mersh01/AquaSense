-- Delegate linked contact editing without giving a customer general ERP update rights.
INSERT INTO permissions (code, module, action, description)
VALUES ('portal.account.self.contact', 'portal', 'contact', 'Update contact details of the linked customer only');

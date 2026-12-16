-- FR-POR-002: customer self-service request submission and progress tracking

INSERT INTO permissions (code, module, action, description) VALUES
    ('portal.request.self.read', 'portal', 'read', 'View own service requests and progress'),
    ('portal.request.self.create', 'portal', 'create', 'Submit service requests for own connections');

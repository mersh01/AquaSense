-- Development-only database roles (adjust for production deployment).
CREATE ROLE aquasense_app LOGIN PASSWORD 'aquasense_dev_password';
GRANT CONNECT, CREATE ON DATABASE aquasense TO aquasense_app;
GRANT USAGE, CREATE ON SCHEMA public TO aquasense_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO aquasense_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO aquasense_app;
CREATE EXTENSION IF NOT EXISTS "pgcrypto";
CREATE EXTENSION IF NOT EXISTS postgis;
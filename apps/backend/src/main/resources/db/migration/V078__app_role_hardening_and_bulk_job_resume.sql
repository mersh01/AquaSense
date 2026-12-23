-- Runtime role must not create schema objects; migrations use a separate Flyway role in production.

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'aquasense_app') THEN
        REVOKE CREATE ON SCHEMA public FROM aquasense_app;
        ALTER ROLE aquasense_app NOSUPERUSER NOBYPASSRLS;
    END IF;
END $$;

ALTER TABLE billing_bulk_issuance_jobs
    ADD COLUMN IF NOT EXISTS next_page_index INT NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX IF NOT EXISTS uq_bulk_job_result_connection
    ON billing_bulk_issuance_job_results (job_id, service_connection_id);

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = current_user) THEN
        EXECUTE format(
                'ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO aquasense_app',
                current_user);
        EXECUTE format(
                'ALTER DEFAULT PRIVILEGES FOR ROLE %I IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO aquasense_app',
                current_user);
    END IF;
END $$;
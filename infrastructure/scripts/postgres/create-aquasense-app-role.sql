-- Idempotent runtime role provisioning (run as superuser before Flyway).
-- Prefer the shell wrapper so the password is not echoed in process listings:
--   AQUASENSE_DB_PASSWORD='…' ./create-aquasense-app-role.sh postgresql://postgres@localhost/aquasense
--
-- Manual psql example:
--   psql -v ON_ERROR_STOP=1 -v app_password="$AQUASENSE_DB_PASSWORD" -f create-aquasense-app-role.sql

\set ON_ERROR_STOP on

\if :{?app_password}
\else
\echo 'Missing psql variable app_password (set AQUASENSE_DB_PASSWORD and pass -v app_password=...)'
\quit 1
\endif

SELECT CASE
    WHEN EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'aquasense_app') THEN
        format('ALTER ROLE aquasense_app PASSWORD %L', :'app_password')
    ELSE format(
        'CREATE ROLE aquasense_app LOGIN PASSWORD %L NOSUPERUSER NOBYPASSRLS',
        :'app_password')
    END AS role_ddl
\gset

:role_ddl
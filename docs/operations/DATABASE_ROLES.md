# PostgreSQL roles (runtime and migrations)

## Why

Migration `V003__tenant_row_level_security.sql` creates `aquasense_app` with a development password. **Do not edit applied migrations.** Provision and rotate secrets outside Flyway.

Production must use:

- A **migration role** (`AQUASENSE_FLYWAY_USER`, not `aquasense_app`) for schema changes.
- The **`aquasense_app`** runtime role (`AQUASENSE_DB_USER`) with `NOSUPERUSER` / `NOBYPASSRLS`.

## New database (before first `flyway migrate`)

1. Create the database and migration role (your platform standard).
2. Create `aquasense_app` with a strong secret:

```bash
export AQUASENSE_DB_PASSWORD='generate-a-strong-secret'
./infrastructure/scripts/postgres/create-aquasense-app-role.sh postgresql://flyway@localhost/aquasense
```

3. Run Flyway as the migration superuser/role (see `application-prod.yml` and `SECURITY.md` §15.5).
4. Point the application at `aquasense_app` using `AQUASENSE_DB_PASSWORD`.

On Docker Compose dev, `infrastructure/docker/postgres/init/01-roles.sql` still creates a dev password; override in `.env` for local testing.

## Existing database (rotation)

1. Choose a new password and update your secret store.
2. As superuser or migration role:

```bash
export AQUASENSE_DB_PASSWORD='new-secret'
./infrastructure/scripts/postgres/create-aquasense-app-role.sh postgresql://postgres@localhost/aquasense
```

(`ALTER ROLE` runs when the role already exists.)

3. Rolling restart application instances with the new `AQUASENSE_DB_PASSWORD`.
4. Verify connectivity and RLS integration tests (`OrganizationRowLevelSecurityIntegrationTest`).

## V003 note

If `aquasense_app` was created only by V003, rotation above replaces the embedded password. Future environments should run `create-aquasense-app-role.sh` **before** migrations so V003’s `CREATE ROLE` is a no-op where your wrapper already created the role (Flyway still records V003; the role exists with your secret).
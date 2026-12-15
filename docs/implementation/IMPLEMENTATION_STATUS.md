# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 2 in progress (multi-tenancy and organization)

## Summary

| Phase | Status |
|---|---|
| 0 — Discovery | **Complete** — tracking docs, RTM, ADRs, open questions |
| 1 — Foundation | **Complete** — backend/web/Compose/CI; web build verified |
| 2 — Tenancy & organization | **In progress** — schema, APIs, isolation; web hierarchy UI pending |

## Phase 2 completed (backend)

- Flyway `V002` (tenants, `tenant_settings`, organization hierarchy tables) and `V003` (RLS for tenant-owned tables).
- Platform tenant CRUD + suspend/activate (`/api/v1/platform/tenants`).
- Tenant settings GET/PATCH (`/api/v1/tenant/settings`) with approved defaults on tenant creation.
- Organization levels and units APIs with move, ancestors/children/descendants, cycle prevention.
- `X-Tenant-ID` resolution, membership verification, active-tenant checks; platform operators blocked from tenant routes.
- PostgreSQL `app.tenant_id` session binding for organization and tenant-settings transactions.
- Integration tests: platform tenants, tenant settings, tenant isolation (cross-tenant and platform operator).

## In progress / deferred (Phase 2 exit)

| Item | Status |
|---|---|
| Web organization admin page + `OrganizationSelector` | **Done** (dev BFF proxy + session tenant ID) |
| Full tenant admin UI (create levels/units in browser) | Not started |
| FR-TEN-002 audit trail for suspend/reactivate | Not started (Keycloak/workflow Phase 3+) |
| FR-TEN-003 full OIDC membership resolution | Partial — dev `TENANT_{uuid}` authorities |
| FR-ORG-005 effective-dated assignments | Deferred (optional Phase 2) |
| RLS verification under `aquasense_app` DB role | Migration present; tests use superuser |
| Async tenant context (jobs/events) | Not started |

## Evidence

| Check | Command | Result (2026-12-15) |
|---|---|---|
| Web production build | `npm run build` in `apps/web` | **Passed** |
| Web typecheck / lint | `npm run typecheck`, `npm run lint` | **Passed** |
| Backend tests | `JAVA_HOME=.jdk/jdk-21.0.13.1+2 ./mvnw test` in `apps/backend` | **Passed** (11 tests) |

## Next tasks (ordered)

1. Phase 2 UI: organization level/unit management and shared `OrganizationSelector` (web).
2. Deeper hierarchy tests (move, cycle, descendants scope).
3. Phase 3: Keycloak OIDC, dynamic authorization (FR-IAM-001…).
4. CI: optional Flyway validate job against Postgres service (Phase 1 deferred item).
# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 2 nearing completion → Phase 3 started (Keycloak/OIDC baseline)

## Summary

| Phase | Status |
|---|---|
| 0 — Discovery | **Complete** |
| 1 — Foundation | **Complete** |
| 2 — Tenancy & organization | **Mostly complete** — hierarchy tests, web CRUD forms, tenant suspend audit |
| 3 — Identity & authorization | **Started** — Keycloak Compose, OIDC resource-server profile |

## Phase 2 completed (recent)

- `OrganizationHierarchyIntegrationTest` — move, ancestors/children/descendants, cycle rejection.
- Audit module + `V004__audit_logs`; tenant suspend/activate writes audit rows (`TenantLifecycleAuditIntegrationTest`).
- Web `/admin/organization` — create levels and units via API proxy.
- CI Flyway `validate` step; `flyway-maven-plugin` in backend POM.

## Phase 3 started

- Keycloak 26 in `compose.yaml` with imported `aquasense` realm (dev clients).
- Backend `application-oidc.yml` + `OidcSecurityConfig` (`SPRING_PROFILES_ACTIVE=oidc`).
- `spring-boot-starter-oauth2-resource-server` dependency.

## Remaining (Phase 2 exit / Phase 3)

| Item | Status |
|---|---|
| FR-TEN-003 OIDC membership (not dev authorities) | Phase 3 |
| User/role APIs (FR-IAM-002+) | Phase 3 |
| Async tenant context for jobs/events | Phase 2 exit / Phase 3 |
| RLS tests under `aquasense_app` | Backlog |
| Web OIDC login (Next.js) | Phase 3 |

## Evidence

| Check | Command | Result (2026-12-15) |
|---|---|---|
| Backend tests | `JAVA_HOME` → Microsoft JDK 21, `apps/backend/mvnw test` | **Passed** (15 tests) |
| Web build | `npm run build` in `apps/web` | **Passed** |

## Next tasks (ordered)

1. Application user profiles linked to Keycloak subjects (FR-IAM-002).
2. Roles/permissions schema and APIs (FR-IAM-003…005).
3. Next.js OIDC login flow for web admin.
4. Tenant context propagation for `@Async` / scheduled jobs.
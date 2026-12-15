# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 3 in progress

## Summary

| Phase | Status |
|---|---|
| 0–1 | **Complete** |
| 2 — Tenancy & organization | **Complete** (async tenant context deferred) |
| 3 — Identity & authorization | **In progress** |

## Phase 3 completed (this iteration)

- **`GET /api/v1/users/me/tenants`**: active memberships with tenant name/code (active tenants only).
- **`V008`**: `SELF` and `ASSIGNED_RESOURCE` scopes; `resource_type` / `resource_id` on `user_roles`.
- **Web `ActiveTenantPicker`**: loads memberships via BFF; syncs session tenant + refreshes permission-aware nav.

## Previously delivered (Phase 3)

- Roles, org scope, OIDC, delegation, permission-aware UI, `V006`/`V007`, platform `initialRoleCode`.

## Remaining (Phase 3)

| Item | Status |
|---|---|
| Per-resource `ASSIGNED_RESOURCE` enforcement (customers, meters, etc.) | Blocked on Phase 4 modules |
| Full-stack OIDC E2E in CI | Manual verification only |
| Async tenant context for jobs/events | Backlog |

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (30 tests) |
| Web `typecheck` + `build` | **Passed** |

## Next tasks

1. Permission-aware navigation tied to selected tenant across admin shell (not only org page).
2. Phase 4 customer module groundwork when roadmap advances.
3. Optional: CI job with Keycloak + `oidc` profile smoke test.
# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 3 in progress (organizational scope on roles)

## Summary

| Phase | Status |
|---|---|
| 0–1 | **Complete** |
| 2 — Tenancy & organization | **Complete** (async tenant context deferred) |
| 3 — Identity & authorization | **In progress** |

## Phase 3 completed (this iteration)

- Flyway **`V007`**: `access_scope`, `valid_from`, `valid_until` on `user_roles`.
- **Organizational scope**: `OrganizationUnitAccessEvaluator` enforces `TENANT`, `ORGANIZATION_UNIT`, and `SUBTREE` on organization unit APIs.
- **Role assignments**: `POST /api/v1/user-roles` accepts scope and validity; platform membership supports optional `initialRoleCode` (e.g. `TENANT_ADMIN`).
- **Docs**: Keycloak OIDC local path in `docs/operations/LOCAL_DEVELOPMENT.md`.
- **Tests**: `OrganizationScopeIntegrationTest` (sibling region denied under subtree assignment).

## Previously delivered (Phase 3)

- Roles/permissions (`V006`), OIDC user provisioning, tenant settings authz, delegation guards, web Auth.js.

## Remaining (Phase 3)

| Item | Status |
|---|---|
| Full-stack OIDC E2E in CI | Manual verification only |
| FR-IAM-004 assigned-resource / self scopes | Not started |
| Async tenant context for jobs/events | Backlog |

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (29 tests) |
| Web build | **Passed** (prior run) |

## Next tasks

1. Frontend permission-aware navigation using `GET /api/v1/users/me/permissions`.
2. Assigned-resource and self organizational scopes (FR-IAM-004 completion).
3. Optional: platform `platform.tenant.manage` permission beyond Spring `PLATFORM_OPERATOR`.
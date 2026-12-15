# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 3 in progress (authorization baseline)

## Summary

| Phase | Status |
|---|---|
| 0–1 | **Complete** |
| 2 — Tenancy & organization | **Complete** (async tenant context deferred) |
| 3 — Identity & authorization | **In progress** — memberships, roles/permissions, backend enforcement started |

## Phase 3 completed (this iteration)

- Flyway `V006`: `permissions`, `roles`, `role_permissions`, `user_roles` + RLS + permission seed.
- **Authorization** module: catalog and tenant role APIs, `PermissionAuthorizer`, `GET /api/v1/users/me/permissions`.
- Default role bootstrap on tenant create (`TENANT_MEMBER`, `TENANT_ADMIN`) via domain events.
- Default `TENANT_MEMBER` assignment when membership is granted.
- Organization REST endpoints gated by `organization.read` / `organization.manage`.
- Tests: `RolePermissionIntegrationTest`.

## Remaining (Phase 3)

| Item | Status |
|---|---|
| Web OIDC login (Next.js) | **In progress** — Auth.js + Keycloak provider, BFF Bearer token; E2E with `oidc` backend profile pending |
| JWT user sync filter on all OIDC requests | Partial (`/users/me` syncs JWT) |
| FR-IAM-004 org subtree / validity periods | Not started |
| FR-IAM-006 privilege escalation rules | Not started |
| Async tenant context for jobs/events | Backlog |

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (24 tests) |
| Web build | **Passed** (prior run) |

## Next tasks

1. Next.js OIDC login for admin UI (Keycloak `aquasense-web`).
2. Extend permission checks to tenant settings and platform membership APIs where appropriate.
3. Organization-scoped authorization (FR-IAM-004 subtree / ABAC).
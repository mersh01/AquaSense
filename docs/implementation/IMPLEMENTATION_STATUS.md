# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 3 in progress (identity profiles and tenant memberships)

## Summary

| Phase | Status |
|---|---|
| 0–1 | **Complete** |
| 2 — Tenancy & organization | **Complete** (async tenant context deferred) |
| 3 — Identity & authorization | **In progress** — users, memberships, `/users/me`, membership-based tenant access |

## Phase 3 completed (this iteration)

- Flyway `V005`: `users`, `tenant_memberships` + RLS on memberships.
- **Identity** module: profile sync from JWT principal, `GET /api/v1/users/me`.
- Platform `POST /api/v1/platform/tenants/{tenantId}/memberships` to grant access.
- `OrganizationTenantAccessVerifier` honors DB memberships (not only dev `TENANT_{uuid}` authorities).
- Tests: `TenantMembershipAccessIntegrationTest`, `PlatformTenantMembershipControllerTest`.

## Remaining (Phase 3)

| Item | Status |
|---|---|
| Roles / permissions tables and APIs (FR-IAM-003…005) | Not started |
| Web OIDC login (Next.js) | Not started |
| JWT user sync filter on all OIDC requests | Partial (`/users/me` syncs JWT) |
| Async tenant context for jobs/events | Backlog |

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (20 tests) |
| Web build | **Passed** (prior run) |

## Next tasks

1. Flyway roles, permissions, `user_roles` per `DATABASE_DESIGN.md`.
2. Authorization service and backend permission checks (FR-IAM-005).
3. Next.js OIDC login for admin UI.
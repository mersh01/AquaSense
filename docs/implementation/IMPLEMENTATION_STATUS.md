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

- **Web permission-aware UI**: `AdminNav` shows Organization link from `organization.read`; org admin page hides create forms without `organization.manage` (BFF → `GET /users/me/permissions`).
- Shared `lib/permissions.ts` permission helpers (visibility only; backend remains authoritative).

## Previously delivered (Phase 3)

- `V006`/`V007`, OIDC, roles, org scope enforcement, delegation, Auth.js, platform `initialRoleCode`.

## Remaining (Phase 3)

| Item | Status |
|---|---|
| Full-stack OIDC E2E in CI | Manual verification only |
| FR-IAM-004 assigned-resource / self scopes | Not started |
| Tenant selector + permissions for OIDC users (beyond dev tenant UUID) | Backlog |
| Async tenant context for jobs/events | Backlog |

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (29 tests, prior run) |
| Web `typecheck` + `build` | **Passed** (permission-aware UI) |

## Next tasks

1. FR-IAM-004 assigned-resource and self scopes.
2. Web tenant membership picker for signed-in users (not only dev `X-Tenant-ID` UUID).
3. Broader admin modules gated by permission catalog as features land.
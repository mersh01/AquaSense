# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 4 started (customers); Phase 3 substantially complete

## Summary

| Phase | Status |
|---|---|
| 0–1 | **Complete** |
| 2 — Tenancy & organization | **Complete** (async tenant context deferred) |
| 3 — Identity & authorization | **Substantially complete** (OIDC CI smoke deferred) |
| 4 — Customers | **In progress** — FR-CUS-001 foundation |

## Phase 4 completed (this iteration)

- **`V009__customers`**: `customers` table + RLS + `customer.*` permissions.
- **Customer** Spring Modulith module: paginated list, get, create, patch with permission checks.
- **Web**: `/admin/customers`, header tenant picker + permission-aware **Customers** nav link.
- **Tests**: `CustomerIntegrationTest` (register + tenant isolation).

## Phase 3 closure notes

Delivered: Keycloak/OIDC path, memberships, roles/permissions, org scope, delegation, `/users/me/*`, permission-aware UI. Deferred: automated full-stack OIDC CI, async tenant context for jobs.

## Remaining (Phase 4)

| Item | Status |
|---|---|
| FR-CUS-002 customer accounts | Not started |
| FR-CUS-003 service connections | Not started |
| FR-CUS-004 search/filter by scope | Not started |

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (32 tests) |
| Web `typecheck` + `build` | **Passed** |

## Next tasks

1. `customer_accounts` + default account on registration (FR-CUS-002).
2. `service_connections` with `organization_unit_id` (FR-CUS-003).
3. Customer search/filter API (FR-CUS-004).
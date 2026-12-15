# AquaSense Implementation Status

**Last updated:** 2026-12-15  
**Repository branch:** `main` (ahead of `origin/main`)  
**Phase:** 4 in progress (customers & connections)

## Summary

| Phase | Status |
|---|---|
| 0–3 | **Substantially complete** |
| 4 — Customers & connections | **In progress** — near Phase 4 exit criteria for core CRUD |

## Phase 4 completed (this iteration)

- **`V011`**: `service_connection_status_history` with RLS.
- **Connection lifecycle (partial FR-CUS-005)**: validated status transitions, `PATCH /service-connections/{id}`, `GET .../status-history`; org scope on updates.
- **Connection list filters**: `status`, `customerId`.
- **Web**: `/admin/connections` (list, create, suspend/reconnect, history); `/admin/customers/[id]` accounts view; **Connections** nav link.

## Previously (Phase 4)

- `V009`/`V010`, customer search, accounts, connection create APIs, customer admin UI.

## Remaining (Phase 4)

| Item | Status |
|---|---|
| PostGIS `location` on connections | Deferred |
| Formal approval workflows for status changes | Future (workflow module) |
| Customer documents | Not started |
| Import (FR-CUS-007) | Not started |

## Evidence

| Check | Result (2026-12-15) |
|---|---|
| Backend tests (`mvnw test`, JDK 21) | **Passed** (35 tests) |
| Web `typecheck` + `build` | **Passed** |

## Next tasks

1. Close FR-CUS-002/003/004 in RTM after final acceptance review.
2. Customer–connection association UI on customer detail.
3. Phase 5 device registry (per roadmap) when Phase 4 exit criteria signed off.